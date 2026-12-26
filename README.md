# ViaAR 🚆

Aplicación Android nativa y moderna para consultar el estado del servicio, horarios en vivo y seguimiento GPS de la red ferroviaria metropolitana (Trenes Argentinos / SOFSE).

Diseñada bajo los lineamientos de **Material 3 Expressive**, con soporte completo de tema dinámico (Material You) y optimizada para máxima velocidad y eficiencia.

---

## ✨ Características

- 🟢 **Estado de Líneas en Vivo:** Estado operativo de las líneas metropolitanas (Roca, Mitre, Sarmiento, San Martín, Belgrano Sur, Tren de la Costa).
- ⏱️ **Próximas Salidas en Tiempo Real:** Estimaciones minuto a minuto por estación origen y destino consultando la API oficial de SOFSE.
- 🗺️ **Seguimiento GPS en Mapa:** Ubicación satelital en vivo de las formaciones en movimiento sobre OpenStreetMap (osmdroid), con un pin temático estilo Google Maps.
- ⭐ **Estaciones y Recorridos Favoritos:** Guardado rápido de estaciones individuales o trayectos frecuentes para acceso inmediato.
- 🎨 **Material 3 Expressive & Monet:** Soporte de tema claro/oscuro dinámico y **Themed Icon** adaptable en Android 13+.
- ⚡ **Ultra Liviana:** Compilación de producción con R8 y optimización de recursos (~4.3 MB).

---

## 🛠️ Stack Tecnológico

- **Lenguaje:** Kotlin
- **UI:** Jetpack Compose + Material 3
- **Arquitectura:** Clean Architecture + MVI / MVVM modularizada
- **Inyección de Dependencias:** Dagger Hilt
- **Persistencia Local:** Room Database
- **Networking:** Retrofit + OkHttp + Kotlinx Serialization
- **Mapas:** OpenStreetMap (`osmdroid`)

---

## 📦 Instalación

Podés descargar la última APK lista para instalar desde la sección de **[Releases](https://github.com/nicodiaz101/ViaAR/releases)** o recibir actualizaciones automáticas con **Obtainium**:

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.moovar.android%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fnicodiaz101%2FViaAR%22%2C%22author%22%3A%22nicodiaz101%22%2C%22name%22%3A%22ViaAR%22%7D">
  <img src="assets/badge_obtainium.png" alt="Get it on Obtainium" height="60" />
</a>

---

## 📄 Licencia

Este proyecto está bajo la Licencia **[MIT](LICENSE)**.
Los íconos y símbolos vectoriales se basan en **Google Material Symbols** bajo licencia **Apache 2.0**.

---

## ⚠️ Aviso Legal / Disclaimer

Este proyecto es un desarrollo independiente y de código abierto sin fines de lucro. **No está afiliado, respaldado ni asociado de ninguna manera con Trenes Argentinos, SOFSE ni con ningún organismo gubernamental.**

Toda la información sobre horarios y estado del servicio es de carácter meramente informativo y proviene de fuentes públicas de consulta. Las marcas, nombres comerciales y logotipos mencionados pertenecen a sus respectivos titulares.

