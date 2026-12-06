# Parche Tetoco para Winlator 11.2

La documentación completa está en [`../TETOCO_PATCH.md`](../TETOCO_PATCH.md).

Resumen:

- Esta carpeta contiene los archivos que el workflow copia al código fuente de
  Winlator antes de compilar.
- El parche agrega el bridge TCP multi-touch (`127.0.0.1:47832`) y la opción de
  orientación por shortcut.
- El mouse sigue activo para menús/UI; el gameplay usa los touches del bridge.
- El bridge conecta recién con el primer toque real (lazy-connect).
- Si el plugin no está, queda el fallback de mouse de un solo dedo.

Para compilar: ejecutar el workflow **Build Winlator Tetoco** o usar
`apply.sh` / `winlator.patch` desde la raíz del repo.

El workflow de `main` compila por defecto `tetoco-11.2-official` (baseline
`3981d86`) porque los cambios nuevos de Vortek en `main` rompen D3D11 en
Tetote. Para compilar `main`, lanzar el workflow con `source_ref = main`.
