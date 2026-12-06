<p align="center">
	<img src="logo.png" width="376" height="128" alt="Winlator Logo" />
</p>

# Winlator

Winlator is an Android application that lets you to run Windows (x86_64) applications with Wine and Box86/Box64.<br>
This repository stores the latest updates for the Winlator app source.<br>
For more information and releases, please visit the main repository: https://github.com/brunodev85/winlator

## Tetoco multi-touch patch (fork)

This branch includes a multi-touch bridge and a shortcut orientation option for
Tetote Connect. The bridge runs over TCP on `127.0.0.1:47832`, connects on the
first real touch, and keeps the normal mouse path active for menus.

Every push to `main` builds the APK and publishes it to **GitHub Releases**
(tag `tetoco-<run>`).

The workflow builds the known-good `tetoco-11.2-official` branch by default
(baseline `3981d86`). Newer upstream Vortek changes on `main` break D3D11 in
Tetote (`d3d11: failed to create factory (80004005)`) and leave the game black.
To build `main` on purpose, run the workflow manually with `source_ref = main`.

See [TETOCO_PATCH.md](TETOCO_PATCH.md) for the full documentation (in Spanish):
build, install, shortcut configuration, verification and troubleshooting.

# Credits and Third-party apps

- GLIBC Patches by [Termux Pacman](https://github.com/termux-pacman/glibc-packages)
- Wine ([winehq.org](https://www.winehq.org/))
- Box86/Box64 by [ptitseb](https://github.com/ptitSeb)
- Mesa (Turnip/Zink/VirGL) ([mesa3d.org](https://www.mesa3d.org))
- DXVK ([github.com/doitsujin/dxvk](https://github.com/doitsujin/dxvk))
- VKD3D ([gitlab.winehq.org/wine/vkd3d](https://gitlab.winehq.org/wine/vkd3d))
- CNC DDraw ([github.com/FunkyFr3sh/cnc-ddraw](https://github.com/FunkyFr3sh/cnc-ddraw))

Special thanks to all the developers involved in these projects.<br>
Thank you to all the people who believe in this project.