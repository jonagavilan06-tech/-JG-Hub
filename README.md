# JG Hub

Centro de control personal para Android.

## Estado actual

Primera base del proyecto:
- Aplicación Android nativa con Kotlin y Jetpack Compose.
- Persistencia local con Room.
- Alta y eliminación de proyectos.
- Estructura inicial de GitHub Actions para compilar y ejecutar pruebas.
- SDK mínimo Android 7.0 (API 24), para mantener compatibilidad de instalación amplia.

Las tarjetas de Analizador APK, Herramientas TV, Historial técnico y Generador de prompts son puntos de entrada visuales iniciales; sus módulos funcionales se implementarán por fases. No representan funciones terminadas en esta versión.

## Requisitos de compilación

- JDK 17
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Android SDK 35

## Compilar

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

## Privacidad

La arquitectura prevista es offline-first. La base inicial guarda los proyectos en una base de datos Room local y no requiere cuentas ni servicios externos.
