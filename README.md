# JG Hub

## Versión 0.8.0 — análisis de referencias DEX a APIs

- El analizador inspecciona las tablas de métodos de los archivos DEX incluidos en el APK, sin ejecutar el paquete.
- Cuenta referencias a métodos del framework Android y compara una lista explícita de APIs conocidas con el Android mínimo seleccionado.
- Informa la API desde la que está disponible cada referencia conocida y marca posibles bloqueos para la versión seleccionada.
- El catálogo de APIs es deliberadamente parcial: una ausencia de alertas no garantiza compatibilidad. La detección no reemplaza pruebas de ejecución ni análisis de bibliotecas nativas, reflexión, código dinámico o servicios externos.
- No se cambia el DEX ni el manifiesto en esta etapa. El objetivo es generar un diagnóstico verificable antes de implementar transformaciones automáticas.

## Versión 0.7.0 — evaluación de Android mínimo deseado

- El analizador permite seleccionar versiones desde Android 5.0/API 21 hasta Android 16/API 36.
- Compara el Android mínimo solicitado con el minSdk declarado en el APK y explica si el requisito de instalación lo bloquea.
- Explica por separado el significado de minSdk y targetSdk: targetSdk no representa la versión Android máxima compatible.
- La evaluación distingue el control de instalación de la compatibilidad real de ejecución. No modifica el APK ni afirma que cambiar el manifiesto adapte el código.
- La siguiente etapa del editor deberá inspeccionar llamadas a APIs, recursos, bibliotecas y dependencias antes de proponer cambios automáticos; cualquier modificación binaria requerirá reconstrucción, firma nueva y verificaciones.

## Versión 0.6.0 — análisis APK ampliado

- Escaneo local de indicadores textuales relacionados con Google Play Billing, compras, suscripciones, funciones Premium/Pro y licencias.
- Cada coincidencia muestra categoría, palabra detectada y archivo interno donde apareció.
- El escaneo es heurístico: encuentra referencias de texto en DEX y recursos legibles, pero no descompila métodos, no reconstruye el flujo de ejecución y no confirma por sí solo que una suscripción esté implementada o activa.
- Esta fase es de diagnóstico y no modifica APK ni altera licencias. La edición de aplicaciones propias se desarrollará en una fase separada con mecanismos verificables y pruebas.

Centro de control personal para Android, desarrollado con Kotlin, Jetpack Compose y Room.

## Versión 0.5.1 — funciones implementadas

- Panel principal con alta, edición y eliminación de proyectos, y apertura de enlaces web HTTP/HTTPS desde cada tarjeta.
- Precarga de proyectos personales solo durante la inicialización inicial. Después de eliminar todos los proyectos o restaurar una copia vacía, la aplicación respeta la lista vacía y no vuelve a insertar ejemplos.
- Registro de tareas con prioridad, estado y eliminación.
- Registro de problemas con gravedad, solución y estado de resolución.
- Notas/documentos de texto locales vinculables a proyectos, con edición y eliminación.
- Archivos adjuntos a notas mediante el selector del sistema, con permiso persistente de lectura, apertura externa, limpieza del permiso al quitar la última referencia y liberación de permisos si falla el guardado de la referencia en la base de datos. Al eliminar notas/proyectos o restaurar copias también se liberan permisos no utilizados; los archivos originales nunca se borran.
- Historial técnico con dispositivo, proyecto, comando, resultado, interpretación, conclusión y clasificación de evidencia.
- Analizador local de APK: nombre, paquete, versión, SDK mínimo/objetivo, permisos, arquitecturas nativas detectadas únicamente a partir de bibliotecas `.so` en carpetas ABI reconocidas y huella SHA-256 del certificado cuando Android la expone.
- Evaluación preliminar de SDK y ABI para TV TOKYO (Android 7/API 24/armeabi-v7a) y Redmi 12C (Android 14/API 34/arm64-v8a y armeabi-v7a).
- Generador de comandos ADB para Termux con validación de IPv4, puerto y nombre de paquete.
- Generador de prompts técnicos a partir de la información que introduce el usuario.
- Importación y análisis local de inventarios de paquetes pegados desde ADB, mediante un analizador independiente con pruebas unitarias para formatos válidos, líneas inválidas y duplicados.
- Generación de comandos para instalación de APK individual o por lote desde Termux.
- Copias de seguridad JSON para proyectos, notas, tareas, problemas e historial técnico, con lectura consistente dentro de una transacción, validación del contenido generado antes de exportar, validador independiente y pruebas unitarias de formato, versión, colecciones obligatorias, IDs duplicados, nombres vacíos, elementos inválidos y referencias incorrectas en todas las colecciones vinculadas; límite de 25 MB y restauración transaccional. Los archivos adjuntos no se incluyen en el JSON y siguen en el almacenamiento original del teléfono.
- Tema oscuro/claro persistente.
- Base de datos local Room y migraciones versionadas de la 1 a la 5, con prueba automatizada Robolectric (sin emulador) de actualización desde una base v1 que verifica conservación de proyectos, creación de tablas y borrado en cascada de adjuntos.
- Esquemas de Room exportados durante CI y publicados como artefacto para conservar la definición de la base de datos de cada compilación.

## Límites importantes

- El analizador APK no instala ni ejecuta aplicaciones. Rechaza archivos mayores de 200 MB y elimina el archivo temporal al finalizar el análisis.
- La compatibilidad calculada es preliminar: comprobar minSdk y ABI no garantiza que una aplicación funcione en el dispositivo. No analiza servicios externos, dependencias propietarias, restricciones del fabricante ni comportamiento en ejecución.
- JG Hub genera comandos ADB; no establece por sí misma una conexión ADB ni ejecuta comandos en la TV.
- El generador de prompts no llama a modelos de IA ni transmite información.
- Los datos permanecen en la base local de la aplicación. No se requieren cuentas ni servicios de pago.
- Los archivos adjuntos se referencian mediante URI del proveedor de almacenamiento. Si el archivo original se mueve o elimina, el enlace puede dejar de funcionar. Las copias JSON no contienen los archivos adjuntos ni los transfieren a otro dispositivo. Al restaurar una copia, las referencias a adjuntos existentes se eliminan junto con las notas anteriores; los archivos originales no se borran.

## Dispositivos de referencia

- Teléfono: Xiaomi Redmi 12C, Android 14, 4 GB RAM.
- TV: TOKYO TVTOKSF32SM-N, Android 7.0/API 24, ABI armeabi-v7a.

## Compilación

- JDK 17
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Android SDK 35

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

GitHub Actions ejecuta la compilación y las pruebas unitarias y publica el APK debug como artefacto.
