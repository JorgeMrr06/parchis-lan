# PARCHÍS LAN — Proyecto final

**Informe técnico, arquitectura, casos de uso y evidencia**  
ITSON · Arquitectura de Software · 4 de diciembre de 2026  
Integrante identificado: Jorge Alberto Murrieta Acedo · Versión 1.0.1

## Enlaces
- Repositorio: https://github.com/JorgeMrr06/parchis-lan
- Storyboard: https://www.figma.com/make/tmZmTqNTISo2fjKnyp8SVu/PARCHIS-ST-JM?fullscreen=1&t=M4UOx6hGK15OOv6y-1&code-node-id=0-6
- Video VDPJ.mp4 (19 de noviembre): https://drive.google.com/drive/folders/1gAwHwWBVhE-vyScftIhffO-Yspf9BWa7

## Descripción y arquitectura
Aplicación Java Swing para 2–4 jugadores en LAN. El anfitrión ejecuta un servidor TCP autoritativo que valida turnos y movimientos y distribuye el estado. Integra CU-01 registro/unión, CU-02 inicio, CU-03 dado/movimiento, CU-04 abandono y CU-05 cierre/estadísticas. JDBC usa SQLite local por defecto o MySQL compartido al configurar PARCHIS_DB_URL. Se guardan perfiles, partidas, participantes, eventos y resultados; las preferencias son locales.

Estilo aplicado: cliente-servidor, coherente con documentación previa y TCP final. Calidad: consistencia por validación del servidor; interoperabilidad TCP; actualización ante abandono; cambio de persistencia por configuración; portabilidad Java 17. No se implementa TLS ni alta disponibilidad.

## Casos de uso
- **CU-01:** registrar perfil; anfitrión crea sala; otros ingresan IP/puerto/código; servidor valida, agrega y sincroniza. Alternos: nombre vacío, sala llena, código incorrecto o falla de conexión. Postcondición: perfil guardado y visible.
- **CU-02:** anfitrión inicia con al menos dos jugadores listos; servidor valida, guarda partida/participantes y notifica. Alternos: no anfitrión, jugadores insuficientes/no listos. Postcondición: estado inicial común.
- **CU-03:** jugador activo lanza; servidor valida y habilita movimientos; jugador elige ficha; servidor valida, aplica reglas, registra y sincroniza. Alternos: turno ajeno, movimiento ilegal, sin movimientos; seis da tiro extra y tres seises aplican penalización.
- **CU-04:** jugador pulsa Abandonar y confirma; servidor registra, retira fichas, desconecta y actualiza al resto. Alternos: cancelar conserva sesión; salida del anfitrión puede cerrar partida.
- **CU-05:** servidor detecta cuatro fichas en meta, registra ganador/fecha/evento y el historial calcula partidas y victorias. Alternos: cierre por abandono o base no disponible.

## Modelo 4+1 y reutilización
Modelo_Parchis_Final.mdj contiene casos de uso, análisis, diseño Java, componentes y despliegue. El escenario +1 es una partida completa. No se copió código de otra aplicación. Swing/Java SE son APIs estándar; SQLite JDBC 3.54.1.0 y MySQL Connector/J 26.10.0 se incluyen sin modificar; el storyboard se reutiliza como referencia visual.

## Pruebas y evidencia
El equipo aportó VDPJ.mp4, grabado el 19 de noviembre, como demostración global. No se recibieron marcas de tiempo o capturas independientes; no se declara una nueva prueba en dos PCs ni MySQL en vivo.
- CP-CU-01: registro, sala y unión — [video Drive](https://drive.google.com/drive/folders/1gAwHwWBVhE-vyScftIhffO-Yspf9BWa7)
- CP-CU-02: inicio con jugadores listos — [video Drive](https://drive.google.com/drive/folders/1gAwHwWBVhE-vyScftIhffO-Yspf9BWa7)
- CP-CU-03: dado, movimiento y sincronización — [video Drive](https://drive.google.com/drive/folders/1gAwHwWBVhE-vyScftIhffO-Yspf9BWa7)
- CP-CU-04: abandono y actualización — [video/código](https://drive.google.com/drive/folders/1gAwHwWBVhE-vyScftIhffO-Yspf9BWa7)
- CP-CU-05: cierre, ganador e historial — [video/código](https://drive.google.com/drive/folders/1gAwHwWBVhE-vyScftIhffO-Yspf9BWa7)

## Ejecución
Windows 10/11, JDK/JRE 17+, 2–4 equipos LAN, firewall privado, TCP 5050. En el anfitrión se crea sala y se comparte IPv4/puerto/código; otros se unen, confirman y el anfitrión inicia.

MySQL 8 opcional: crear base parchis y usuario; configurar PARCHIS_DB_URL, PARCHIS_DB_USER y PARCHIS_DB_PASSWORD en los equipos. La app crea las tablas de src/main/resources/schema-mysql.sql. Quitar PARCHIS_DB_URL usa SQLite en %LOCALAPPDATA%\Parchis\parchis.db.

NetBeans abre como proyecto Maven por pom.xml; run.bat compila con JDK 17+. Se compiló con compatibilidad Java 17 y el JAR se abrió. Maven no está instalado y no había MySQL activo, así que MySQL no se validó en vivo.

## Integrante
Jorge Alberto Murrieta Acedo: integración general y CU-01 a CU-05. No se encontraron otros nombres en los artefactos disponibles.
