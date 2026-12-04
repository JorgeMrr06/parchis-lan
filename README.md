# PARCHÍS LAN

Juego de mesa multijugador para Windows, desarrollado en Java Swing. Una computadora crea la sala y actúa como anfitriona; las demás se conectan por TCP a través de la red local. El servidor valida las jugadas y transmite el estado compartido. El proyecto admite SQLite para el modo local y MySQL para compartir perfiles, partidas, eventos y estadísticas.

## Documentación del proyecto

- [Diagrama ACDU](docs/DIAGRAMACDU.pdf)
- [Storyboard del equipo](docs/Storyboard-Equipo-JM.pdf)
- [Reporte final del proyecto](docs/entrega-final/Reporte_Final_Parchis.pdf)
- [Modelo 4+1 editable de StarUML](docs/entrega-final/Modelo_Parchis_Final.mdj)
- [Paquete del ejecutable JAR](docs/entrega-final/JARs_Parchis.zip)
- [Guía del JAR](docs/entrega-final/LEEME_EJECUTABLES.txt)
- [Versión editable del reporte](docs/entrega-final/Reporte_Final_Parchis.md)

## Instalar y jugar

Para Windows de 64 bits, descarga `dist/PARCHIS-1.0.1.exe` y ejecútalo. El instalador crea un acceso directo en el menú Inicio y en el escritorio. Incluye su propio runtime de Java, así que las computadoras donde se instale no necesitan tener Java instalado.

También está disponible `dist/PARCHIS-1.0.1-portable.zip`: descomprímelo en una carpeta y abre `PARCHIS.exe`. No requiere instalación ni Java aparte.

Para jugar por LAN, todas las computadoras deben estar en el mismo Wi-Fi o red Ethernet. Una crea la sala y comparte la IP, el puerto y el código; las otras se conectan con esos datos. En la computadora anfitriona, permite PARCHIS en el firewall de Windows para redes privadas. El puerto predeterminado es 5050; no es necesario abrir puertos del router.

## Ejecutar desde el código fuente

1. Instala un JDK 17 o posterior.
2. Descomprime o copia la carpeta completa del proyecto en cada computadora.
3. En Windows, abre run.bat. El programa compila el código y abre la ventana.
4. La primera vez, crea tu perfil y elige un color.

También se puede crear un JAR ejecutable con Maven:

    mvn clean package
    java -jar target/parchis-lan-1.0.1.jar

## Jugar por LAN

1. En la computadora anfitriona, elige **Crear sala**, indica de 2 a 4 jugadores y pulsa **Crear sala**.
2. Comparte con el equipo la dirección IP, el puerto y el código de cuatro caracteres que aparecen en la sala de espera.
3. En cada otra computadora, abre PARCHÍS, registra el perfil y elige **Unirse a sala**. Introduce la IP, el puerto y el código.
4. Todos pulsan **Confirmar estado**. El anfitrión pulsa **Iniciar partida** cuando haya al menos dos jugadores listos.

Las computadoras deben estar en el mismo Wi-Fi o red Ethernet. Si Windows pregunta si PARCHÍS puede aceptar conexiones, permite el acceso en redes privadas. El puerto predeterminado es 5050; se puede cambiar desde **Ajustes** si ya está ocupado. No es necesario abrir puertos del router para jugar dentro de la misma LAN.

Si no se conecta, en la computadora anfitriona ejecuta `ipconfig` y usa la **Dirección IPv4** del adaptador Wi-Fi o Ethernet activo. No uses una dirección de VirtualBox, VMware o VPN. En **Unirse a sala**, se puede pegar la dirección completa `IP:puerto` o escribir solo la IP y llenar el puerto por separado. Confirma también que el firewall permita PARCHÍS en redes privadas.

## Reglas incluidas

- Cuatro fichas por jugador; se requiere un 5 para sacar una ficha de casa.
- Se avanza en el sentido de las flechas y se necesita el número exacto para llegar al final.
- Las casillas seguras protegen las fichas. Capturar en una casilla no segura devuelve la ficha rival a casa y avanza 20 espacios la ficha capturadora cuando el recorrido lo permite.
- Dos fichas del mismo color en una casilla forman una barrera que no se puede atravesar. Una barrera propia se puede romper moviendo una de sus fichas.
- Sacar un 6 permite volver a lanzar. Al obtener tres seises consecutivos, la última ficha movida que siga en el recorrido vuelve a casa y el turno pasa.
- Gana quien lleva sus cuatro fichas a la meta.

Las reglas de Parchís tienen variantes locales; aquí se usa una versión simplificada para este proyecto escolar.

## Configurar MySQL

El juego usa SQLite local de forma predeterminada. Para guardar perfiles e historial en MySQL, crea la base y un usuario de aplicación en MySQL 8:

```sql
CREATE DATABASE parchis CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'parchis_app'@'%' IDENTIFIED BY 'CAMBIA_ESTA_CLAVE';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER ON parchis.* TO 'parchis_app'@'%';
```

En cada computadora que use la base compartida, configura las variables de entorno antes de iniciar el juego. Usa la IP del servidor MySQL, no `127.0.0.1`, cuando el servidor esté en otra computadora:

```powershell
$env:PARCHIS_DB_URL = 'jdbc:mysql://127.0.0.1:3306/parchis?serverTimezone=UTC'
$env:PARCHIS_DB_USER = 'parchis_app'
$env:PARCHIS_DB_PASSWORD = 'CAMBIA_ESTA_CLAVE'
java -jar target/parchis-lan-1.0.1.jar
```

La aplicación crea las tablas al iniciar. `profiles` conserva nombre, correo y color; `games` y `game_players` registran partidas, participantes, ganador y fichas terminadas; `game_events` guarda las acciones. La vista **Partidas recientes** consulta las partidas terminadas y las victorias del perfil. El esquema de referencia está en `src/main/resources/schema-mysql.sql`.

Para volver al modo local, quita `PARCHIS_DB_URL`, `PARCHIS_DB_USER` y `PARCHIS_DB_PASSWORD` del entorno. SQLite guarda la base en `%LOCALAPPDATA%\Parchis\parchis.db` en Windows (o en `~/.parchis/parchis.db` en otros sistemas). Su esquema está en `src/main/resources/schema.sql`.

Si MySQL está en otra computadora, habilita su acceso solo para la red privada del equipo y utiliza un usuario con permisos sobre la base `parchis`. No expongas el puerto de MySQL a Internet.
