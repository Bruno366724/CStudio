# Cambios de estabilidad y robustez para CStudio

Objetivo: dejar lo que ya existe estable, coherente y difícil de romper, ANTES de agregar funciones nuevas (capas, etc.).
Fecha límite de entrega: 2 de diciembre de 2026. Las prioridades de abajo están pensadas para eso.

## Reglas generales (las mismas de siempre)
- Respeta la estructura actual (brush/, drawing/, storage/, ui/). Un archivo por responsabilidad, con un comentario corto en español al inicio.
- No agregues librerías nuevas. Cambios pequeños y localizados; no refactorices lo que no se menciona.
- Todo acceso a disco fuera del hilo principal.
- Trabaja por pasos. Al terminar cada paso: `.\gradlew assembleDebug`, `.\gradlew connectedDebugAndroidTest`, y avísame. Si algo falla, corrígelo antes de seguir.
- Cada corrección lleva su prueba (instrumentada o unitaria) cuando se pueda. Si una prueba no es posible, explica por qué.
- Al final actualiza `ExampleInstrumentedTest.kt` (o archivos de prueba nuevos) y `CONTEXTO_PROYECTO.md`, y dame un resumen de archivos modificados.
- Si un punto resulta ser falso positivo (ya funciona bien), dímelo con la evidencia y sigue con el siguiente. No inventes cambios.

Prioridades: **P0** = antes del 2 de diciembre, sí o sí. **P1** = antes del 2 de diciembre si hay tiempo. **P2** = después de la entrega.

---

## PASO A – Crashes y pérdida visible de datos (P0)

### A1. Bitmaps cargados desde disco podrían ser inmutables (VERIFICAR PRIMERO)
- Dónde: `ProjectStorage.loadProject` usa `BitmapFactory.decodeFile(path)` sin opciones.
- Problema: sin `inMutable = true`, Android devuelve un bitmap inmutable. `DrawingView.replaceLayer` y `History` hacen `Canvas(bitmap)`, que lanza `IllegalStateException: Immutable bitmap passed to Canvas constructor` con bitmaps inmutables. Las pruebas actuales nunca abren un proyecto ya guardado en el editor (solo crean uno nuevo), así que no lo detectarían.
- Corrección: decodificar con `BitmapFactory.Options().apply { inMutable = true; inPreferredConfig = Bitmap.Config.ARGB_8888 }`. Asegurar además que el resultado sea ARGB_8888 (si no lo es, convertir con `copy(ARGB_8888, true)` y reciclar el original). Aplica esto aunque ya te funcione: no cuesta nada y lo hace explícito.
- Prueba: crear proyecto, dibujar, guardar, `loadProject`, pasarlo a `DrawingView.replaceLayer(takeOwnership = true)`, dibujar un trazo, hacer undo/redo y verificar píxeles. Repetir con rotación (recrear la Activity en el proyecto abierto).

### A2. El dibujo desaparece mientras se usa el borrador (vista previa)
- Dónde: `DrawingView.onDraw`, rama `strokeBrush.isEraser`.
- Problema: tras la optimización del Paso 1, `saveLayer` solo cubre el rectángulo del trazo y el `drawBitmap(layerBitmap)` ocurre SOLO dentro de esa capa. Fuera del rectángulo no se dibuja el bitmap, así que mientras se arrastra el borrador sin soltar, el resto del dibujo no se ve (solo el papel blanco). Reaparece al soltar. Ninguna prueba actual cubre el borrador.
- Corrección sugerida (resultado visual idéntico al commit):
  1. Dibujar el bitmap completo normalmente.
  2. `canvas.save()`, `clipRect(bounds)`, rellenar `bounds` con `paperPaint` (tapa el interior).
  3. `saveLayer(bounds)`, dibujar el bitmap + `replayStroke` con DST_OUT, `restoreToCount`, y restaurar el clip.
  Así evitas costuras en los bordes del rectángulo y mantienes el layer acotado.
- Prueba: dibujar un punto negro en (100,100); iniciar un trazo de borrador lejos de ahí SIN soltar; renderizar la vista con `drawView` y comprobar que (100,100) sigue negro y que el interior del trazo muestra papel. Luego soltar y comprobar que el resultado coincide con la vista previa.

### A3. Snapshots reciclados mientras el hilo IO todavía los usa
- Dónde: `MainActivity.saveCurrentProject` y `MainActivity.exportDrawing`.
- Problema: `snapshot.recycle()` está en un `finally` fuera de `withContext(Dispatchers.IO)`. Si el scope se cancela (giro de pantalla, cierre de la Activity) durante el guardado o la exportación, `withContext` retorna con `CancellationException` mientras el hilo IO sigue comprimiendo, y el `finally` recicla el bitmap en uso → `IllegalStateException: Can't compress a recycled bitmap`, guardado/exportación abortados y a veces crash.
- Corrección: hacer que el trabajo IO no sea cancelable y que el recycle ocurra dentro del mismo bloque:
  ```kotlin
  withContext(NonCancellable + Dispatchers.IO) {
      try { /* guardar o exportar */ } finally { snapshot.recycle() }
  }
  ```
  (`onPause` ya usa `NonCancellable`, pero igualmente recicla en un `finally` externo; unifícalo.) Para la exportación, usar un scope que sobreviva a la Activity o mostrar el Toast solo si la Activity sigue viva.
- Prueba: iniciar exportación de 4096×4096 y recrear la Activity a mitad; verificar que el archivo queda completo (o limpio, sin fila huérfana) y que no hay crash.

### A4. Excepciones no capturadas en corrutinas y OOM en el exportador
- Dónde: `MainActivity` (autosave, onPause, navegación, exportación) e `ImageExporter.export`.
- Problema 1: solo se capturan `IOException` y `OutOfMemoryError`. Cualquier otra excepción (por ejemplo `IllegalStateException` de `snapshotLayer`, `SecurityException` de MediaStore) sube a `lifecycleScope` y cierra la app. Para "no debe romperse nada", falta una red de seguridad.
- Problema 2: `ImageExporter.export` hace `catch (exception: Exception)`, que NO atrapa `OutOfMemoryError`. Si ocurre OOM al escribir (JPG/PDF grandes), la fila de MediaStore queda con `IS_PENDING = 1` y un archivo parcial, sin limpiar.
- Corrección: en cada `launch` y en el `action` del autosave, agregar `catch (e: Exception)` final que registre en Logcat y muestre un Toast genérico ("No se pudo guardar", etc.) sin cerrar la app (reglas: relanzar `CancellationException`). En `ImageExporter`, limpiar la URI insertada también ante `OutOfMemoryError` (capturar, borrar con `contentResolver.delete`, relanzar).
- Prueba: prueba del exportador que simule fallo al escribir (por ejemplo con un `ContentResolver` falso o un bitmap reciclado) y verifique que no queda ninguna fila pendiente.

### A5. Se puede dibujar mientras la app guarda, carga o navega
- Dónde: `MainActivity.navigateHome`, `saveCurrentProject`, `restoreInitialScreen`.
- Problema: (a) en `navigateHome`, el snapshot se toma, se guarda de forma asíncrona (puede tardar segundos en 4096×4096) y luego se reemplaza la capa; cualquier trazo hecho durante ese tiempo se pierde. (b) Tras girar la pantalla, el editor aparece con un lienzo vacío por defecto (1920×1080) y se puede dibujar antes de que cargue el proyecto real; esos trazos se descartan. (c) Doble toque en "Inicio", en Atrás o en dos proyectos distintos lanza dos corrutinas en paralelo.
- Corrección: agregar a `DrawingView` una propiedad `inputEnabled` (si es false, `onTouchEvent` devuelve true sin hacer nada). Desactivarla mientras se guarda/carga/navega y reactivarla al terminar. Agregar en `MainActivity` una bandera `isBusy` que ignore toques repetidos en Inicio, Atrás, Abrir y Nuevo. Mostrar un indicador "Guardando…" o "Cargando…" cuando la operación dure más de unos instantes.
- Prueba: llamar dos veces seguidas a `navigateHome`/`openProject` y verificar que solo se ejecuta una; verificar que con `inputEnabled = false` un toque no dibuja.

---

## PASO B – Integridad de datos del proyecto (P0 salvo indicación)

### B1. Se guarda siempre, aunque no haya cambios (y cambia la fecha de modificación)
- Dónde: `saveCurrentProject`, `onPause`, `ProjectStorage.saveProject`.
- Problema: abrir un proyecto y volver a Inicio (o simplemente pausar la app, abrir el diálogo de permisos, cambiar de ventana) reescribe todo el PNG y actualiza `modifiedAt`. Resultado: la galería "ordenada por última modificación" se desordena sin que ella haya dibujado nada, y se escriben 64 MB a disco innecesariamente (riesgo de corrupción y desgaste).
- Corrección: bandera `dirty` en `MainActivity` (se pone en `true` en `onStrokeCommitted`, incluido undo/redo/clear; se pone en `false` solo después de un guardado exitoso; si el guardado falla, vuelve a `true`). `saveCurrentProject` y `onPause` retornan sin hacer nada si `!dirty`.
- Prueba: abrir proyecto, volver a Inicio sin dibujar, y comprobar que `modifiedAt` no cambió; dibujar, volver, y comprobar que sí cambió.

### B2. Un `project.json` dañado vuelve invisible un dibujo que sigue existiendo
- Dónde: `ProjectStorage.listProjects` / `ProjectMetadata.validate`.
- Problema: si el JSON es inválido o no pasa la validación (incluso por algo menor), el proyecto se omite de la galería y nunca más se puede abrir, aunque `layer_0.png` esté intacto. Además esas carpetas quedan para siempre en disco.
- Corrección: (1) antes de reemplazar `project.json`, conservar una copia `project.json.bak` y usarla como respaldo al leer. (2) Si no hay JSON utilizable pero existe una capa PNG legible, reconstruir metadatos mínimos (nombre "Recuperado", dimensiones leídas del PNG con `inJustDecodeBounds`, una capa). (3) Al iniciar, limpiar archivos `*.tmp` huérfanos y carpetas vacías o incompletas (por ejemplo, creación de proyecto que falló a la mitad). Ante una versión desconocida (> 2), NO borrar ni tocar nada: dejar el proyecto intacto y avisar.
- Prueba: corromper `project.json` con la capa intacta y verificar que aparece como recuperado y se abre; verificar que una versión 3 no se modifica.

### B3. Operaciones de almacenamiento sin el mutex común
- Dónde: `renameProject`, `deleteProject`, `createProject` en `MainActivity`.
- Problema: solo cargar/guardar usan `projectSaveMutex`. Un guardado de `onPause` en curso podría solaparse con un renombrado o borrado del mismo proyecto.
- Corrección: envolver todas las operaciones de `ProjectStorage` llamadas desde la UI con el mismo mutex.

### B4. Si el guardado falla al salir, el usuario queda atrapado (P1)
- Dónde: `navigateHome` y el botón Atrás.
- Problema: si `saveCurrentProject()` falla (disco lleno), `navigateHome` retorna y el usuario no puede salir del editor, solo ve un Toast.
- Corrección: diálogo con "Reintentar" y "Salir sin guardar" (con confirmación explícita de que se perderán los cambios desde el último guardado).

### B5. `renameProject` actualiza `modifiedAt` (P2, decisión de diseño)
- Renombrar mueve el proyecto al primer lugar de la galería. Decidir si eso es lo deseado; si no, conservar `modifiedAt` y registrar el renombrado aparte. Documentarlo en `CONTEXTO_PROYECTO.md`.

---

## PASO C – Memoria con lienzos grandes (P0 el C1, P1 el resto)

### C1. History guarda dos bitmaps por trazo; el último cambio puede ocupar 128 MB
- Dónde: `History.commit`, `HistoryEntry`.
- Problema: cada entrada guarda `before` y `after` del rectángulo. Un trazo que cubre casi todo un lienzo de 4096×4096 ocupa 2 × 64 MB. Como la entrada recién agregada nunca se descarta (correcto), el pico real es: capa 64 MB + historial 128 MB + snapshot de guardado 64 MB (+ copia de exportación) ≈ 320 MB o más. Puede dar `OutOfMemoryError` en dispositivos medios.
- Corrección: guardar solo `before`. Al deshacer, capturar la región actual como `after` (justo antes de restaurar `before`) y conservarla para el rehacer. Actualizar `byteSize`/`historyBytes` cuando se cree `after`. Si falta memoria al deshacer, capturar `OutOfMemoryError`, avisar con el mensaje de memoria y dejar la entrada en la pila sin perder el dibujo.
- Prueba: la prueba existente de "Limpiar" en 4096×4096 debe seguir pasando; agregar una con varios trazos grandes y comprobar que el consumo de `historyBytes` es la mitad y que undo/redo restauran píxeles exactos.

### C2. Si falla la captura de `after`, el trazo queda dibujado pero sin historial ni autosave
- Dónde: `DrawingView.finishStroke`.
- Problema: el trazo ya se pintó en el bitmap y, si `history.commit` lanza OOM, se llama a `onMemoryError` pero NO a `onStrokeCommitted`, así que el cambio no se autoguarda ni se puede deshacer.
- Corrección: invocar `onStrokeCommitted` igualmente (el bitmap sí cambió). Con C1 este caso casi desaparece.

### C3. Exportación con copias de más
- Dónde: `ImageExporter.composeOnWhite`, `MainActivity.exportDrawing`.
- Problema: `snapshotLayer()` devuelve una copia inmutable y luego `composeOnWhite` crea otra copia completa para JPG/fondo blanco. En 4096×4096 son 128 MB extra innecesarios.
- Corrección: permitir un snapshot mutable para exportar y componer el fondo blanco in situ (dibujar blanco debajo con `DST_OVER`), o exportar PNG/WEBP transparente directamente sin copia adicional.
- Prueba: exportar 4096×4096 en cada formato (hoy solo se prueba con 64×64) y verificar tamaño, MIME y fondo.

### C4. Advertencia de memoria del diálogo "Nuevo proyecto" (P2)
- Hoy muestra la memoria de una capa (ancho × alto × 4). El uso real durante la edición es varias veces mayor. Ajustar el texto o el umbral para reflejarlo. Elegir una sola unidad (MB decimales o MiB) y usarla de forma consistente con el umbral de 32.

### C5. PDF grande (P1)
- Las páginas PDF usan píxeles como puntos (4096 px = 56 pulgadas). Verificar que un PDF de 4096×4096 se genera sin OOM y se abre. Opcional: documentar o escalar a un tamaño de página razonable.

---

## PASO D – Gestos, lápiz y vista (D1 y D2 P0 para la tableta; resto P1)

### D1. Rechazo de palma mínimo con S Pen
- Dónde: `DrawingView.onTouchEvent` (`ACTION_POINTER_DOWN`, `updateGesture`).
- Problema: `isStylus` se evalúa solo con `getToolType(0)`. Si la palma apoya mientras se dibuja con el lápiz, el segundo puntero dispara `finishStroke()` + pan/zoom usando las coordenadas del lápiz y de la palma, y el lienzo salta o se hace zoom solo. Es el escenario normal de uso en la tableta.
- Corrección mínima: seguir los punteros por id. Mientras haya un puntero `TOOL_TYPE_STYLUS` activo, ignorar punteros de dedo (no iniciar transformación, no cancelar ni terminar el trazo). Si llega un lápiz mientras hay un trazo o gesto de dedo en curso, cancelarlo y empezar con el lápiz.
- Prueba: secuencia sintética lápiz DOWN → dedo POINTER_DOWN → MOVE → UP: el trazo del lápiz debe terminar completo y el viewport no debe cambiar. Validar en la tableta real.

### D2. Zoom máximo y límites del desplazamiento
- Dónde: `Viewport` (`MIN_ZOOM`, `MAX_ZOOM`, `updateGesture`).
- Problema: el zoom máximo es 8 × `fitScale`. En un lienzo 4096×4096 en un celular (fitScale ≈ 0.25) el máximo es ~2× (200 %): no se puede llegar a nivel de píxel. Además el desplazamiento no tiene límites: se puede sacar el lienzo por completo de la pantalla (solo "Ajustar" lo recupera).
- Corrección: `maxScale = max(fitScale * 8f, 8f)` (al menos 800 %). Limitar el pan para que al menos una parte del lienzo quede visible.
- Prueba: unitaria/instrumentada de `Viewport` con lienzos 64×64, 1920×1080 y 4096×4096.

### D3. El zoom se pierde al cambiar el tamaño de la vista, y cada giro recrea la Activity
- Dónde: `DrawingView.onSizeChanged`, `AndroidManifest.xml`.
- Problema: `onSizeChanged` llama a `resetViewport()` siempre (zoom y posición se pierden con teclado, multiventana o plegado). Cada giro recrea la Activity, recarga el proyecto desde disco y se pierde TODO el historial de deshacer.
- Corrección: conservar el zoom/pan relativos al cambiar de tamaño (solo resetear la primera vez o si se pidió "Ajustar"). Evaluar `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"` en `MainActivity` para no recrearla en giros/redimensionados (Compose y la View se adaptan solos); si se hace, probar que Home y el editor se vean bien al girar.

### D4. Undo/redo/limpiar durante un trazo
- Dónde: `DrawingView.undo`/`redo`/`clear`.
- Problema: `clear()` cancela el trazo, pero `undo()`/`redo()` modifican el bitmap mientras hay un trazo en curso (por ejemplo, tocar "Deshacer" con la otra mano). Resultado inconsistente entre vista previa y commit.
- Corrección: ignorar o cancelar primero el trazo en curso en los tres métodos.

### D5. `strokeBounds()` se calcula en cada frame y asigna objetos (P1)
- Dónde: `DrawingView.onDraw` → `strokeBounds()`.
- Problema: crea un `Rect` por frame (contra la regla de no asignar objetos en `onDraw`) y recorre todos los puntos cada vez; el costo crece con trazos largos.
- Corrección: mantener los mínimos/máximos y el ancho máximo de forma incremental en `recordPoint` y reutilizar un `Rect` preasignado.

### D6. Tamaño del pincel (P2, decisión de diseño)
- `widthFor` usa `sizeDp * density / fitScale`: el tamaño en píxeles de lienzo depende del tamaño de la pantalla y del lienzo. En un lienzo 4096 en celular, el mínimo (1 dp) son ~10 px de lienzo, demasiado grueso para detalles. Considerar expresar el tamaño en píxeles de lienzo. No cambiar sin avisarme (afecta la sensación del pincel).

### D7. El borrador ignora la opacidad (P2)
- La opacidad solo afecta al pincel; con el borrador el slider no hace nada. Decidir: aplicar opacidad al borrador (borrado parcial) o deshabilitar/atenuar el slider cuando el borrador está activo.

---

## PASO E – Coherencia con lo pedido y pulido de la interfaz (P1 salvo indicación)

### E1. Tocar un proyecto no lo abre
- Dónde: `HomeScreen`.
- Cambios.txt pide: "Al tocar un proyecto se abre" y "renombrar/borrar con mantener pulsado o menú". Hoy solo abre el botón "Abrir"; la tarjeta no es clicable y no hay mantener pulsado.
- Corrección: `Card(onClick = ...)` para abrir, `combinedClickable(onLongClick = ...)` para abrir el menú. Mantener el botón de opciones. Cuidar que las pruebas existentes sigan pasando.

### E2. `recycle()` manual de miniaturas en Compose (riesgo de crash)
- Dónde: `HomeScreen`, `DisposableEffect(projects) { onDispose { ...recycle() } }`.
- Problema: reciclar bitmaps que Compose todavía puede estar dibujando produce `Canvas: trying to use a recycled bitmap`. Las miniaturas pesan ~256 KB cada una.
- Corrección: quitar el `recycle()` manual y dejar que el GC se encargue.

### E3. Nombres largos y recarga de Home
- `maxLines = 1` sin `overflow = TextOverflow.Ellipsis` en el nombre del proyecto. Además, tras renombrar/borrar se muestra el spinner y desaparece la grilla; mejor mantener la lista visible mientras recarga.

### E4. Nombre de archivo exportado puede colisionar
- Dónde: `ImageExporter.buildDisplayName`.
- Formato actual `yyyyMMdd_HHmm`: dos exportaciones en el mismo minuto generan el mismo nombre (en Android 8–9 puede sobrescribir o fallar). Usar `yyyyMMdd_HHmmss`. Mantener el resto de la regla de limpieza de caracteres.

### E5. El Toast de exportación no usa el resultado real
- Dónde: `MainActivity.exportDrawing`.
- Ignora `ExportResult.folder` y recompone el texto a mano. Usar `result.folder` para que el mensaje siempre coincida con la ruta usada.

### E6. Contradicción sobre el tamaño por defecto del diálogo
- `Cambios.txt` (Paso 3) dice que el preset por defecto es "Cuadrado 2048 × 2048", pero el Paso 1, `CONTEXTO_PROYECTO.md`, el código y las pruebas usan HD 1920 × 1080. El código y las pruebas son consistentes entre sí: conservar HD y corregir `Cambios.txt` / documentación.

### E7. Pequeños detalles de UI
- `ExportDialog`: el `Slider` con `steps = 98` dibuja 100 marcas; usar `steps = 0` y redondear el valor.
- `CanvasDimensions.isValid(value, value)` se usa para validar un solo lado en `NewProjectDialog`; agregar `isValidSide(value)`.
- `NewProjectDialog` repite el texto del preset por defecto como `String` literal ("HD 1920 × 1080"); referenciar el objeto preset para que no se desincronice.
- Tema: la ventana usa `Theme.Material.Light` mientras Compose puede estar en modo oscuro (destello blanco al abrir y barras de estado mal contrastadas). Alinear el tema XML con el modo claro/oscuro.
- Miniaturas: se guardan como cuadrados 256×256 con barras blancas para lienzos rectangulares y con reducción de baja calidad desde 4096 px. (P2) Conservar la proporción y reducir en dos pasos.

### E8. Respaldo automático de Android (P2)
- `allowBackup="true"` con reglas vacías intenta respaldar `filesDir/projects` en Google Drive y supera el límite de 25 MB silenciosamente. Decidir una política: excluir `projects/` explícitamente o desactivar el respaldo.

---

## PASO F – Código muerto, documentación y pruebas

### F1. Código sin uso o con nombre engañoso
- `ProjectStorage.loadLatestProject` y `loadLatestOrCreate` solo los usan las pruebas (la app abre Home, no el último dibujo). Decidir: eliminarlos junto con sus pruebas, o conservarlos y documentar para qué sirven.
- `DrawingView.canvasWidth/canvasHeight` no se usan fuera de la clase. `MainActivity.createNewProject` tiene parámetros por defecto que nadie usa.
- Quitar imports sin uso al final (no es urgente).

### F2. `CONTEXTO_PROYECTO.md` desactualizado
- "Exportar PNG con MediaStore" → ahora son 4 formatos.
- "Deshacer/rehacer: guardar copia del rectángulo antes de cada trazo" → documentar la política real (límite de 20 pasos y de memoria, y lo que cambie en C1).
- "carga del último proyecto" → la app abre Home; solo se recarga el proyecto abierto al recrear la Activity.
- En Bloque 5, "Lienzos de tamaños predefinidos" ya está hecho (queda pendiente papel de colores/cuadriculado).
- Agregar la lista de archivos de prueba y lo que cubren. Limpiar la sección "Problema actual / último error" cuando no haya nada.

### F3. Pruebas nuevas (resumen de lo que falta cubrir)
1. Abrir un proyecto guardado en el editor y dibujar encima (A1).
2. Vista previa del borrador sin perder el resto del dibujo (A2).
3. Exportar 4096×4096 en PNG, JPG, WEBP y PDF (C3, C5).
4. Fallo de exportación no deja filas pendientes (A4).
5. Doble navegación y entrada bloqueada durante el guardado (A5).
6. Abrir y volver sin dibujar no cambia `modifiedAt` (B1).
7. Metadatos dañados con capa intacta → proyecto recuperado; versión desconocida intacta (B2).
8. Historial con trazos grandes: memoria y píxeles exactos (C1).
9. Lápiz + palma: el trazo no se interrumpe ni cambia el viewport (D1).
10. Límites de zoom y pan en `Viewport` (D2).
11. Recrear la Activity en el editor conserva proyecto y lienzo (D3).

---

## PASO G – Entrega y respaldo (P0, hazlo al final, antes del 2 de diciembre)

1. Verificar en la tableta Samsung real: el valor de `canvas.maximumBitmapWidth` (log temporal) para confirmar que un lienzo de 4096×4096 se dibuja sin el error "trying to draw too large bitmap" y probar un proyecto de 4096×4096 con el S Pen.
2. Preparar una compilación **release** firmada con una keystore propia (fuera del repositorio, ya ignorada en `.gitignore`) y un `versionCode`/`versionName` coherentes. El APK debug es notablemente más lento.
3. IMPORTANTE: guardar la keystore y su contraseña en un lugar seguro y con copia de respaldo. Si luego se instala una actualización firmada con otra clave, Android obliga a desinstalar y **se pierden todos sus dibujos**. Probar instalar una actualización encima (`adb install -r`) antes de entregar.
4. Considerar (P1) una opción simple de "Exportar copia de seguridad" de los proyectos, ya que todo vive en almacenamiento privado de la app.

---

## Orden recomendado
1. A1, A2, A3, A4, A5 (crashes y pérdidas visibles).
2. B1, B2, C1 (integridad y memoria).
3. D1, D2 y verificación en la tableta.
4. G (compilación release y respaldo).
5. El resto (B3, B4, C2–C5, D3–D5, E, F) según el tiempo que quede. Lo que no entre se pasa a P2 sin culpa.
