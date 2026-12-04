package com.winlator.widget;

import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;

import com.winlator.math.XForm;
import com.winlator.xserver.ScreenInfo;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Sends Android touch events to the TetocoTouch BepInEx plugin.
 *
 * Wire format (little-endian):
 *   header: 'T' 'C' 'T' '1'  version(1)  type(1)  count(uint16)
 *   event : id(uint8) action(uint8) reserved(uint16)
 *           x(float) y(float) pressure(float) timeMs(int32)
 *
 * x/y are normalized 0..1 with the origin at the bottom-left, matching
 * UnityEngine.Touch.position.
 */
public class TouchForwarder {
    public static final int PORT = 47832;
    private static final String TAG = "TetocoTouch";

    private static final int HEADER_SIZE = 8;
    private static final int EVENT_SIZE = 20;
    private static final int MAX_EVENTS = 16;
    private static final int MAX_QUEUE = 32;

    private static final int ACTION_DOWN = 0;
    private static final int ACTION_MOVE = 1;
    private static final int ACTION_UP = 2;
    private static final int ACTION_CANCEL = 3;

    private final LinkedBlockingQueue<byte[]> queue = new LinkedBlockingQueue<>(MAX_QUEUE);
    private final float[] point = new float[2];

    private volatile boolean running = false;
    private volatile boolean connected = false;
    private volatile Socket socket;
    private Thread writerThread;

    public boolean isConnected() {
        return connected;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        writerThread = new Thread(this::writerLoop, "TetocoTouchForwarder");
        writerThread.setDaemon(true);
        writerThread.start();
        Log.i(TAG, "forwarder started, target 127.0.0.1:" + PORT);
    }

    public synchronized void stop() {
        running = false;
        connected = false;
        closeSocket();
        if (writerThread != null) {
            writerThread.interrupt();
            writerThread = null;
        }
        queue.clear();
        Log.i(TAG, "forwarder stopped");
    }

    public void forward(MotionEvent event, float[] xform, ScreenInfo screenInfo) {
        if (event == null || xform == null || screenInfo == null) return;
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) return;

        int actionMasked = event.getActionMasked();
        if (actionMasked == MotionEvent.ACTION_HOVER_ENTER ||
            actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
            actionMasked == MotionEvent.ACTION_HOVER_EXIT) return;

        int pointerCount = event.getPointerCount();
        if (pointerCount <= 0) return;
        if (!running) start();

        int actionIndex = event.getActionIndex();
        List<TouchPoint> points = new ArrayList<>(pointerCount);

        for (int i = 0; i < pointerCount; i++) {
            int action;
            switch (actionMasked) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN:
                    action = (i == actionIndex) ? ACTION_DOWN : ACTION_MOVE;
                    break;
                case MotionEvent.ACTION_MOVE:
                    action = ACTION_MOVE;
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                    action = (i == actionIndex) ? ACTION_UP : ACTION_MOVE;
                    break;
                case MotionEvent.ACTION_CANCEL:
                    action = ACTION_CANCEL;
                    break;
                default:
                    continue;
            }

            XForm.transformPoint(xform, event.getX(i), event.getY(i), point);
            float nx = clamp(point[0] / (float)screenInfo.width);
            float ny = clamp(1.0f - (point[1] / (float)screenInfo.height));

            points.add(new TouchPoint(
                event.getPointerId(i),
                action,
                nx,
                ny,
                event.getPressure(i),
                (int)(event.getEventTime() & 0x7fffffffL)
            ));
        }

        if (points.isEmpty()) return;
        if (points.size() > MAX_EVENTS) points = points.subList(0, MAX_EVENTS);

        byte[] packet = encode(points);
        if (!queue.offer(packet)) {
            // Drop the oldest frame instead of building latency.
            queue.poll();
            queue.offer(packet);
        }
    }

    private static float clamp(float value) {
        if (value < 0.0f) return 0.0f;
        if (value > 1.0f) return 1.0f;
        return value;
    }

    private static byte[] encode(List<TouchPoint> points) {
        ByteBuffer buffer = ByteBuffer.allocate(HEADER_SIZE + points.size() * EVENT_SIZE);
        buffer.order(ByteOrder.LITTLE_ENDIAN);

        buffer.put((byte)'T');
        buffer.put((byte)'C');
        buffer.put((byte)'T');
        buffer.put((byte)'1');
        buffer.put((byte)1); // protocol version
        buffer.put((byte)1); // message type: touch frame
        buffer.putShort((short)points.size());

        for (TouchPoint p : points) {
            buffer.put((byte)p.id);
            buffer.put((byte)p.action);
            buffer.putShort((short)0);
            buffer.putFloat(p.x);
            buffer.putFloat(p.y);
            buffer.putFloat(p.pressure);
            buffer.putInt(p.timeMs);
        }

        return buffer.array();
    }

    private void writerLoop() {
        byte[] pending = null;
        while (running) {
            try {
                byte[] packet = pending != null ? pending : queue.poll(200, TimeUnit.MILLISECONDS);
                pending = null;
                if (packet == null) continue;

                if (!connected) {
                    Socket s = new Socket();
                    s.setTcpNoDelay(true);
                    s.connect(new InetSocketAddress("127.0.0.1", PORT), 250);
                    socket = s;
                    connected = true;
                    Log.i(TAG, "connected to plugin on 127.0.0.1:" + PORT);
                }

                OutputStream out = socket.getOutputStream();
                out.write(packet);
                out.flush();
            }
            catch (InterruptedException e) {
                break;
            }
            catch (Exception e) {
                if (connected) Log.w(TAG, "bridge disconnected: " + e.getMessage());
                connected = false;
                closeSocket();
                try {
                    Thread.sleep(500);
                }
                catch (InterruptedException ie) {
                    break;
                }
            }
        }
    }

    private void closeSocket() {
        Socket s = socket;
        socket = null;
        if (s != null) {
            try {
                s.close();
            }
            catch (Exception ignored) {}
        }
    }

    private static class TouchPoint {
        final int id;
        final int action;
        final float x;
        final float y;
        final float pressure;
        final int timeMs;

        TouchPoint(int id, int action, float x, float y, float pressure, int timeMs) {
            this.id = id;
            this.action = action;
            this.x = x;
            this.y = y;
            this.pressure = pressure;
            this.timeMs = timeMs;
        }
    }
}
