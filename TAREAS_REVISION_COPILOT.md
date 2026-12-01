# Tareas de revisión para CStudio (para GitHub Copilot)

Lee primero `CONTEXTO_PROYECTO.md`, `TAREAS_COPILOT.md` y `TAREAS_CAPAS_COPILOT.md`. Las **reglas obligatorias de `TAREAS_COPILOT.md` siguen vigentes**: español, sin dependencias nuevas, cambios pequeños y localizados, archivos Kotlin completos y compilables, disco fuera del hilo principal, no tragar `CancellationException`, mantener el manejo de `OutOfMemoryError`, no crear objetos en `onDraw` ni en `onTouchEvent`.

Estas tareas salen de una revisión de código hecha el 26/11/2026 (solo lectura; no se compiló ni se ejecutó nada). Fecha límite del proyecto: **2 de diciembre de 2026**. Si una tarea resulta riesgosa para la fecha, di que conviene recortarla en vez de complicarla.

## Cómo trabajar

1. Una **tarea por vez**, en el orden de abajo. Un commit por tarea.
2. Después de cada tarea, desde la raíz de `CStudio/`:
   1. `.\gradlew assembleDebug`
   2. `.\gradlew testDebugUnitTest`
   3. `.\gradlew connectedDebugAndroidTest`
3. **Las pruebas existentes deben seguir pasando sin modificarlas.** Ojo: 7 pruebas de UI fallan hoy por Espresso en API 37 (ver Tarea 6); un fallo en esas 7 no es culpa de tu cambio, pero no uses eso como excusa para no razonar si tu cambio las rompería en un dispositivo donde sí corren.
4. Si algo falla, pega el log completo y propone primero la corrección mínima.
5. No afirmes que algo quedó validado con el S Pen real. El dispositivo de prueba es un Moto G85 sin lápiz.

---

## Tarea 1: El campo HEX se reescribe mientras se teclea (prioridad alta)

**Archivo:** `ui/ColorValueInputs.kt`.

**Problema.** `hexInput` se declara con `remember(argb, allowAlpha)` y `onValueChange` llama a `onColorChanged` en cada tecla. `parseHex` acepta 3, 4, 6 y 8 dígitos. Al escribir `#FF0000` con un teclado real, `#FF0` ya es un HEX válido de 3 dígitos: el color cambia, `argb` cambia, `remember` se reinicia y el texto pasa a `#FFFF00` **mientras el usuario sigue escribiendo**. Escribir un HEX a mano es imposible o muy confuso.

La prueba actual (`validHexUpdatesColorAndInvalidHexDoesNotApply`) no lo detecta porque `performTextInput` inserta todo el texto de una vez.

**Restricción importante.** Esa misma prueba espera que el color se aplique **sin** pulsar "Done" (`performTextInput("#00FF0080")` y luego comprueba `selectedColor`). Por eso **no** muevas el commit solo a `Done`.

**Qué hacer.**

1. Mantener la aplicación en vivo (`parseHex(input)?.let(onColorChanged)`).
2. Evitar que el texto del campo se reescriba desde `argb` mientras el campo tiene el foco. Por ejemplo: llevar un `isFocused` con `onFocusChanged` y resincronizar `hexInput` desde `argb` solo cuando **no** hay foco (y al perder el foco), en lugar de usar `remember(argb, allowAlpha)` directamente.
3. Mantener el error "HEX no válido" y el `testTag("color-hex-input")`.
4. Mantener que, al cambiar el color desde los campos RGB/HSB/rueda, el campo HEX (sin foco) muestre el valor nuevo (lo comprueba `numericRgbInputUpdatesColorAndHexValue`).

**Prueba a agregar** (en `ColorPickerInputTest.kt`, sin tocar las existentes): simular escritura carácter por carácter (`performTextInput` de `"#"`, `"F"`, `"F"`, `"0"`, `"0"`, `"0"`, `"0"` en llamadas separadas) y comprobar que al final el campo contiene `#FF0000` y que el texto no fue reescrito a mitad de la escritura (por ejemplo, tras `#FF0` el campo sigue mostrando `#FF0`).

---

## Tarea 2: Aviso "La capa está oculta." demasiado insistente

**Archivo:** `MainActivity.kt` (el lambda de `onBlockedDrawing`).

**Problema.** `DrawingView` llama a `onBlockedDrawing` en cada `ACTION_DOWN` con la capa activa oculta. Si la intención era hacer pan o zoom con dos dedos, el primer dedo ya dispara el Toast, y se repite en cada gesto. Para una artista que acerca y mueve el lienzo seguido es molesto.

**Qué hacer.**

1. Limitar el Toast en `MainActivity` (no en `DrawingView`): guardar un `lastBlockedToastMillis` y mostrar el aviso como máximo una vez cada ~2 segundos (`SystemClock.elapsedRealtime()`).
2. **No** cambiar el contrato de `DrawingView.onBlockedDrawing` ni su prueba (`hiddenActiveLayerBlocksDrawingAndIsNotRendered` espera exactamente 1 llamada).

---

## Tarea 3: La recuperación de proyectos descarta capas (riesgo de pérdida de dibujo)

**Archivo:** `storage/ProjectStorage.kt` (`readBackupOrRecover`).

**Problema.** Si `project.json` y `project.json.bak` faltan o están dañados, `readBackupOrRecover` reconstruye los metadatos con **solo la primera** `layer_*.png` (ordenada por nombre). El siguiente guardado normal borra como huérfanas todas las demás capas, así que un proyecto multicapa pierde dibujo. Es poco probable, pero el costo es alto y el arreglo es chico.

**Qué hacer.**

1. En el modo de recuperación, incluir **todas** las `layer_*.png` válidas del directorio, ordenadas por nombre (el orden de apilado real es desconocido; documentarlo en un comentario).
2. Para cada una: `id = "layer-<sufijo>"` (como ya se hace), `visible = true`, `opacidad = 1f`.
3. Validar que cada PNG tenga las mismas dimensiones que la primera y que estén entre 64 y 4096; descartar (sin borrar del disco) las que no coincidan. Respetar `LayerStack.MAX_LAYERS` y `LayerStack.canFit`: si no caben, recuperar solo las primeras que quepan y **no** borrar las demás del disco.
4. Mantener el nombre "Recuperado" y que `recoveryFindsLayerFileWhenLayerZeroIsMissing` (una sola capa `layer_custom.png` → `layer-custom`) siga pasando.

**Pruebas a agregar** (en `LayersInstrumentedTest.kt`):

- Proyecto con 3 capas guardadas; borrar `project.json` y `.bak`; `loadProject` devuelve 3 capas y ningún PNG se elimina.
- Un PNG con dimensiones distintas en el mismo directorio no se incluye pero tampoco se borra.

---

## Tarea 4: Panel de capas: accesibilidad y etiqueta del botón de visibilidad

**Archivo:** `ui/LayersPanel.kt`.

**Problema.** La Fase 5 de `TAREAS_CAPAS_COPILOT.md` pedía `contentDescription`/semántica en español "como en `ColorPalette`", y no está:

- Las filas de capa solo tienen `clickable`, sin `contentDescription`, `selected` ni `role`.
- El botón de visibilidad muestra el **estado** ("Oculta"/"Ver") y no la **acción**, lo que confunde: "Ver" parece un estado y "Oculta" parece una acción.

**Qué hacer.**

1. En cada fila: `Modifier.semantics { contentDescription = "Capa N"; selected = (index == activeLayerIndex); role = Role.Button }` (mismo estilo que `ColorPalette`/`RecentColorsRow`).
2. Cambiar el texto del botón a la acción: "Ocultar" cuando la capa es visible y "Mostrar" cuando está oculta, con `contentDescription` del tipo "Ocultar capa N" / "Mostrar capa N".
3. Mantener objetivos táctiles de al menos 48 dp, el orden de arriba hacia abajo y todo lo demás del panel como está.
4. No agregar librerías de íconos.

---

## Tarea 5: Mensaje de error engañoso al agregar capa y detalles menores

**Archivos:** `MainActivity.kt`, y solo si hace falta `drawing/DrawingView.kt`.

**Problemas.**

1. Al llegar a las 20 capas, `addLayer()` devuelve `false` y se muestra "No hay memoria para más capas en este lienzo.", que es falso en ese caso (el motivo es el límite de capas).
2. `ProjectStorage(filesDir)` se construye en `onCreate`, en el hilo principal, y su constructor ejecuta `cleanupTemporaryFilesAndIncompleteProjects()` (recorre y lee archivos de disco). Con muchos proyectos puede retrasar el arranque.

**Qué hacer.**

1. Distinguir los dos casos en `onAdd`: si `drawingView.layerCount >= LayerStack.MAX_LAYERS` mostrar "Máximo de 20 capas."; si no, mantener "No hay memoria para más capas en este lienzo.".
2. **Solo medir** el punto 2: registrar con `Log.i` cuánto tarda el constructor de `ProjectStorage` con, por ejemplo, 30 proyectos de prueba. **No lo cambies** sin aprobación; si pasa de ~50 ms, proponer opciones (inicialización perezosa o en `Dispatchers.IO` antes de `restoreInitialScreen`) y esperar la decisión.

---

## Tarea 6: Las 7 pruebas de UI que fallan en API 37 (requiere decisión del usuario)

**Archivos:** `gradle/libs.versions.toml` (solo si el usuario aprueba).

**Hechos.** Las 7 fallas son de `ColorPickerInputTest` (5) y `HomeScreenInstrumentedTest` (2), con `NoSuchMethodException: InputManager.getInstance` al inicializar Espresso 3.5.1 en API 37. Antes pasaban en el Moto G85. Las versiones actuales son `espressoCore = "3.5.1"` y `junitVersion = "1.1.5"`.

**Qué hacer.** **No cambies dependencias.** Solo:

1. Buscar en la documentación oficial de AndroidX Test qué versiones de `espresso-core` y `androidx.test.ext:junit` soportan API 37 (el repo ya usa versiones de 2026, así que es probable que existan).
2. Proponer el cambio exacto en `libs.versions.toml` y su riesgo, y **esperar la aprobación del usuario** antes de aplicarlo.
3. Si el usuario lo aprueba: aplicar, ejecutar `.\gradlew connectedDebugAndroidTest` y reportar cuántas de las 50 pruebas pasan.

---

## Tarea 7: Presupuesto de memoria real en el guardado (solo medir)

**Archivos:** ninguno que modificar sin aprobación.

**Contexto.** Los 256 MB de `LAYER_MEMORY_BUDGET` cuentan solo las capas vivas. En el peor caso a 4096 × 4096 se suman: copias de capas modificadas para guardar (hasta 64 MB cada una), hasta 64 MB de historial, la miniatura y el composite de exportación. El pico real puede acercarse a 600 MB. Hay `largeHeap="true"` y OOM capturado, pero no está medido en un dispositivo real.

**Qué hacer (solo medir y reportar).**

1. Con un lienzo de 4096 × 4096 y 4 capas, y un trazo largo en cada capa, medir `Debug.getNativeHeapAllocatedSize()` y `Runtime.totalMemory() - freeMemory()` durante un guardado (`onPause`) y durante una exportación.
2. Reportar los números. Si algún caso pasa de ~400 MB, proponer mitigaciones (por ejemplo, guardar las capas modificadas de una en una, o copiar y escribir cada capa por separado) y **esperar la decisión** antes de implementar.
3. Recordar al usuario que esta medición debe repetirla en la tableta Samsung, no en el Moto G85.

---

## Fuera de alcance

- No agregar funciones nuevas (estabilizador, relleno, formas, animación, etc.). El proyecto está en congelamiento hacia la entrega.
- No tocar el formato de `project.json`, `ImageExporter`, el cálculo del ancho del pincel ni zoom/pan.
- No afirmar que la presión del S Pen, la latencia o el rechazo de palma están validados: eso lo prueba el usuario en la tableta Samsung.

## Checklist final

- [ ] Tarea 1: HEX no se reescribe mientras se teclea (con prueba nueva)
- [ ] Tarea 2: aviso de capa oculta limitado a una vez cada ~2 s
- [ ] Tarea 3: recuperación incluye todas las capas y no borra ninguna (con pruebas nuevas)
- [ ] Tarea 4: panel de capas con semántica y botón "Ocultar"/"Mostrar"
- [ ] Tarea 5: mensaje distinto para límite de 20 capas; medición del constructor de `ProjectStorage` reportada
- [ ] Tarea 6: propuesta de versiones de Espresso/AndroidX Test entregada (aplicada solo si el usuario aprueba)
- [ ] Tarea 7: mediciones de memoria al guardar/exportar reportadas
- [ ] `.\gradlew assembleDebug` y `.\gradlew testDebugUnitTest` exitosos
- [ ] `.\gradlew connectedDebugAndroidTest` ejecutado y resultado reportado
- [ ] Validación manual con S Pen real en la tableta Samsung (pendiente, la hace el usuario)
