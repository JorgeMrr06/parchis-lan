from pathlib import Path
from html import escape
from reportlab.lib import colors
from reportlab.lib.colors import HexColor
from reportlab.lib.pagesizes import letter
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import inch
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, PageBreak, Table, TableStyle, Preformatted, HRFlowable
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont

OUT = Path(__file__).resolve().parent
PDF = OUT / "Reporte_Final_Parchis.pdf"
MD = OUT / "Reporte_Final_Parchis.md"
REPO = "https://github.com/JorgeMrr06/parchis-lan"
FIGMA = "https://www.figma.com/make/tmZmTqNTISo2fjKnyp8SVu/PARCHIS-ST-JM?fullscreen=1&t=M4UOx6hGK15OOv6y-1&code-node-id=0-6"
DRIVE = "https://drive.google.com/drive/folders/1gAwHwWBVhE-vyScftIhffO-Yspf9BWa7"

fontdir = Path(r"C:\Windows\Fonts")
for name, file in [("Arial", "arial.ttf"), ("Arial-Bold", "arialbd.ttf")]:
    if (fontdir / file).exists():
        pdfmetrics.registerFont(TTFont(name, str(fontdir / file)))
normal = "Arial" if "Arial" in pdfmetrics.getRegisteredFontNames() else "Helvetica"
bold = "Arial-Bold" if "Arial-Bold" in pdfmetrics.getRegisteredFontNames() else "Helvetica-Bold"
NAVY, TEAL, BLUE = HexColor("#17324D"), HexColor("#087E8B"), HexColor("#2C6EAB")
INK, MUTED, PALE = HexColor("#253746"), HexColor("#65788A"), HexColor("#F0F5F8")
LIGHTBLUE, LINE = HexColor("#E8F2F8"), HexColor("#CBD7DF")

S = getSampleStyleSheet()
def addstyle(name, **kw): S.add(ParagraphStyle(name=name, **kw))
addstyle("Eyebrow", fontName=bold, fontSize=10, leading=13, textColor=TEAL, spaceAfter=12)
addstyle("CoverTitle", fontName=bold, fontSize=31, leading=36, textColor=NAVY, spaceAfter=10)
addstyle("CoverSub", fontName=normal, fontSize=15, leading=20, textColor=INK, spaceAfter=16)
addstyle("H1x", fontName=bold, fontSize=18, leading=22, textColor=NAVY, spaceBefore=3, spaceAfter=9, keepWithNext=True)
addstyle("H2x", fontName=bold, fontSize=12, leading=15, textColor=TEAL, spaceBefore=7, spaceAfter=4, keepWithNext=True)
addstyle("Bodyx", fontName=normal, fontSize=9, leading=12.5, textColor=INK, spaceAfter=5)
addstyle("Smallx", fontName=normal, fontSize=8, leading=10, textColor=INK, spaceAfter=3)
addstyle("Cellx", fontName=normal, fontSize=7.3, leading=9.2, textColor=INK)
addstyle("CellSmall", fontName=normal, fontSize=6.7, leading=8.2, textColor=INK)
addstyle("HeadCell", fontName=bold, fontSize=7.5, leading=9, textColor=colors.white)
addstyle("Calloutx", fontName=normal, fontSize=8.5, leading=12, textColor=NAVY,
         backColor=LIGHTBLUE, borderColor=HexColor("#B7D3E5"), borderWidth=.6,
         borderPadding=7, spaceBefore=5, spaceAfter=7)
addstyle("Codex", fontName="Courier", fontSize=6.5, leading=8.3, textColor=INK, leftIndent=4, rightIndent=4)

def P(text, style="Bodyx"): return Paragraph(text, S[style])
def L(label, url):
    return P(f'<link href="{escape(url, quote=True)}" color="#2C6EAB"><u>{escape(label)}</u></link>', "Smallx")
def T(rows, widths, small=False, header=True, pad=4):
    data = [[cell if isinstance(cell, Paragraph) else Paragraph(str(cell),
        S["HeadCell" if header and r == 0 else ("CellSmall" if small else "Cellx")])
        for cell in row] for r, row in enumerate(rows)]
    tab = Table(data, colWidths=widths, repeatRows=1 if header else 0, hAlign="LEFT")
    commands = [("VALIGN",(0,0),(-1,-1),"TOP"),("GRID",(0,0),(-1,-1),.35,LINE),
                ("LEFTPADDING",(0,0),(-1,-1),pad),("RIGHTPADDING",(0,0),(-1,-1),pad),
                ("TOPPADDING",(0,0),(-1,-1),pad),("BOTTOMPADDING",(0,0),(-1,-1),pad)]
    if header:
        commands.append(("BACKGROUND",(0,0),(-1,0),NAVY))
        if len(data) > 1: commands.append(("ROWBACKGROUNDS",(0,1),(-1,-1),[colors.white,PALE]))
    tab.setStyle(TableStyle(commands)); return tab

def footer(c, d):
    if d.page > 1:
        w,h = letter; c.saveState(); c.setStrokeColor(LINE); c.setLineWidth(.5)
        c.line(.65*inch,h-.46*inch,w-.65*inch,h-.46*inch)
        c.setFont(normal,7.2); c.setFillColor(MUTED)
        c.drawString(.68*inch,h-.36*inch,"PARCHÍS LAN  |  Informe del proyecto final")
        c.drawRightString(w-.68*inch,h-.36*inch,"Versión 1.0.1")
        c.line(.65*inch,.50*inch,w-.65*inch,.50*inch)
        c.drawString(.68*inch,.32*inch,"Jorge Alberto Murrieta Acedo  ·  Arquitectura de Software")
        c.drawRightString(w-.68*inch,.32*inch,str(d.page)); c.restoreState()

story = [Spacer(1,.45*inch), P("INSTITUTO TECNOLÓGICO DE SONORA  ·  ARQUITECTURA DE SOFTWARE","Eyebrow"),
         Spacer(1,.12*inch), P("PARCHÍS<br/>LAN","CoverTitle"),
         P("Proyecto final: juego multijugador de Parchís en red local","CoverSub"),
         HRFlowable(width="100%",thickness=3,color=TEAL,spaceAfter=18),
         P("Informe técnico, arquitectura, casos de uso y evidencia","H1x"), Spacer(1,.12*inch)]
cover = Table([[P("<b>Integrante identificado</b><br/>Jorge Alberto Murrieta Acedo"),
                P("<b>Aplicación</b><br/>Java Swing · TCP/IP · JDBC")],
               [P("<b>Persistencia</b><br/>SQLite local · MySQL opcional compartido"),
                P("<b>Entrega</b><br/>Versión 1.0.1 · 4 de diciembre de 2026")]],colWidths=[3.4*inch,3.4*inch])
cover.setStyle(TableStyle([("BACKGROUND",(0,0),(-1,-1),PALE),("BOX",(0,0),(-1,-1),.7,LINE),
                           ("INNERGRID",(0,0),(-1,-1),.45,LINE),("VALIGN",(0,0),(-1,-1),"TOP"),
                           ("LEFTPADDING",(0,0),(-1,-1),11),("RIGHTPADDING",(0,0),(-1,-1),11),
                           ("TOPPADDING",(0,0),(-1,-1),10),("BOTTOMPADDING",(0,0),(-1,-1),10)]))
story += [cover,Spacer(1,.38*inch),
          P(f'Repositorio: <link href="{REPO}" color="#2C6EAB"><u>github.com/JorgeMrr06/parchis-lan</u></link>'),
          P(f'Storyboard: <link href="{escape(FIGMA,quote=True)}" color="#2C6EAB"><u>Figma · PARCHIS-ST-JM</u></link>'),
          P(f'Evidencia: <link href="{DRIVE}" color="#2C6EAB"><u>Drive · video demostrativo del 19 de noviembre</u></link>'),
          P("Preparado con base en el código, storyboard y documentos del proyecto.","Smallx"),PageBreak()]

story += [P("Resumen ejecutivo","H1x"),
 P("PARCHÍS LAN es una aplicación de escritorio para que de dos a cuatro jugadores compartan una partida desde computadoras conectadas a la misma red local. Resuelve la coordinación de turnos, la validación de movimientos y la consistencia del tablero sin depender de un servidor público."),
 P("Java Swing presenta las pantallas y TCP/IP comunica la partida. La computadora anfitriona ejecuta un servidor autoritativo que valida acciones y distribuye el estado. Se integran los cinco casos requeridos: registro/unión, inicio, lanzamiento/movimiento, abandono y cierre con estadísticas."),
 P("JDBC conecta la persistencia. SQLite funciona localmente por defecto; al configurar MySQL, el ejecutable crea y usa las tablas compartidas."),
 P("Alcance de la versión entregada","H2x"),
 T([["Área","Implementación"],["Interfaz","Java Swing: perfil, inicio, sala, espera, juego, historial y ajustes."],
    ["Red","Cliente-servidor TCP en LAN; el anfitrión valida y sincroniza."],
    ["Persistencia","SQLite local por defecto; MySQL mediante Connector/J si se configura."],
    ["Ejecutable","Un JAR para la aplicación completa: cliente, anfitrión y persistencia."]],
   [1.2*inch,5.6*inch]),
 P("1. Descripción del proyecto","H1x"),
 P("<b>Problema.</b> En una partida por LAN, cada equipo necesita recibir el mismo estado y evitar acciones fuera de turno. El subsistema de comunicación centraliza la validación."),
 P("<b>Sistema externo.</b> MySQL es el almacenamiento compartido opcional. JDBC y MySQL Connector/J conectan la aplicación con la base. El programa crea el esquema al iniciar; sin MySQL, SQLite mantiene el modo local."),
 P("<b>Información.</b> Se guardan perfiles, partidas, participantes, eventos y resultados. Las preferencias de interfaz son locales; el anfitrión mantiene y comunica el estado activo."),
 P("<b>Pantallas.</b> Perfil, inicio, crear sala, unirse, espera, partida, historial y ajustes."),
 P("2. Estilo arquitectónico y calidad","H1x"),
 P("<b>Cliente-servidor.</b> Coherente con la documentación previa y el TCP de la versión final. Los clientes Swing solicitan acciones; RoomServer, en el anfitrión, valida turnos/reglas, actualiza y difunde el estado. Database selecciona SQLite o MySQL."),
 P("Escenarios de calidad","H2x"),
 T([["Atributo","Estímulo y respuesta","Justificación"],
    ["Consistencia","Acción de jugador; servidor valida turno y difunde el estado actualizado.","RoomServer controla quién puede actuar."],
    ["Interoperabilidad","PCs en LAN comparten sala y mensajes TCP.","GameClient y RoomServer comparten protocolo."],
    ["Salida","Jugador se desconecta; servidor retira fichas y actualiza la partida.","La salida afecta el estado e historial."],
    ["Mantenibilidad","Cambio de SQLite local a base compartida.","Database concentra consultas JDBC."],
    ["Portabilidad","Equipo con JDK 17+ ejecuta la aplicación.","POM fija Java 17; JAR incluye drivers."]],
   [1.0*inch,2.8*inch,3.0*inch],small=True),
 P("No se implementa TLS ni alta disponibilidad del servidor. Se asume una LAN confiable; no se afirman mediciones de latencia o carga.","Calloutx"),
 P("Arquitectura en ejecución","H2x"),
 T([["PC jugador","TCP/IP · 5050","PC anfitriona"],["Swing + GameClient","<--->","Swing + RoomServer + reglas"],["Datos locales","JDBC opcional","SQLite o MySQL compartido"]],
   [2.2*inch,1.35*inch,3.25*inch],header=False)]

story += [Spacer(1,10),P("3. Especificación de casos de uso","H1x"),
 P("Actor principal: Jugador. La aplicación está iniciada y existe un perfil. La versión usa reglas simplificadas; el servidor es autoridad del turno y las jugadas."),
 P("CU-01 · Registrarse y unirse a la sala","H2x"),
 P("<b>Precondición.</b> El anfitrión comparte IP, puerto y código dentro de la misma LAN."),
 P("<b>Básico.</b> 1) Indicar nombre, correo opcional y color. 2) Guardar perfil. 3) Anfitrión crea sala y capacidad. 4) Otros ingresan IP/puerto/código. 5) Servidor valida, agrega y sincroniza jugadores. 6) Todos confirman que están listos."),
 P("<b>Alternos.</b> Nombre vacío, sala llena, código incorrecto o conexión fallida producen aviso y permiten corregir/reintentar; se evita un color ocupado. <b>Postcondición:</b> perfil guardado y jugador visible."),
 P("CU-02 · Iniciar partida","H2x"),
 P("<b>Precondición.</b> Al menos dos jugadores conectados y listos; solo inicia el anfitrión."),
 P("<b>Básico.</b> El anfitrión solicita inicio; el servidor valida rol y condiciones, crea estado, asigna turno, guarda partida/participantes y notifica a todos."),
 P("<b>Alternos.</b> Solicitud ajena, jugadores insuficientes o no listos se rechazan y la sala permanece en espera. <b>Postcondición:</b> estado inicial compartido."),
 P("CU-03 · Lanzar dado y mover ficha","H2x"),
 P("<b>Precondición.</b> Partida activa y turno del jugador."),
 P("<b>Básico.</b> El jugador lanza; servidor valida turno, genera dado y movimientos legales; la UI habilita fichas; el jugador elige una; servidor valida, aplica reglas, registra evento y difunde el estado; el turno avanza."),
 P("<b>Alternos.</b> Turno ajeno, doble lanzamiento o movimiento ilegal se rechazan. Sin movimiento legal se termina turno; seis da tiro extra; tres seises aplican penalización. Con cuatro fichas en meta continúa CU-05. <b>Postcondición:</b> tablero/turno actualizados."),
 P("CU-04 · Abandonar partida","H2x"),
 P("<b>Precondición.</b> Jugador conectado a sala o partida."),
 P("<b>Básico.</b> Pulsa Abandonar y confirma; servidor registra, retira fichas, desconecta y actualiza a los restantes. Si queda uno, cierra y registra según las reglas."),
 P("<b>Alternos.</b> Cancelar conserva la sesión; desconexión involuntaria procesa salida; abandono del anfitrión puede cerrar la sala. <b>Postcondición:</b> salida reflejada en estado e historial."),
 P("CU-05 · Terminar y registrar estadísticas","H2x"),
 P("<b>Precondición.</b> Victoria por cuatro fichas en meta o cierre por abandono."),
 P("<b>Básico.</b> Servidor marca finalizado, guarda ganador/mensaje/fecha, actualiza fichas terminadas, registra evento, notifica a los clientes; historial calcula partidas y victorias."),
 P("<b>Alternos.</b> Cierre por abandono registra según estado. Si la base falla, se informa error. <b>Postcondición:</b> resultado disponible en historial."),
 ]

story += [PageBreak(),P("4. Modelo 4+1 en StarUML","H1x"),
 P("Modelo_Parchis_Final.mdj contiene cinco diagramas alineados con el código Java."),
 P("Casos de uso","H2x"),P("Actor Jugador y los cinco casos de la entrega."),
 P("Lógica de análisis","H2x"),P("PerfilJugador, Sala, Jugador, Partida, Ficha y EventoPartida, con relaciones del dominio."),
 P("Lógica de diseño","H2x"),P("MainWindow, GameView, GameClient, RoomServer, GameSnapshot, GameRules y Database."),
 P("Componentes","H2x"),P("Responsabilidades Swing, TCP, reglas, JDBC, SQLite y MySQL; un solo ejecutable, con RoomServer activo en el anfitrión."),
 P("Despliegue","H2x"),P("PC anfitriona y clientes se conectan por TCP en LAN. SQLite guarda localmente; MySQL puede compartir la persistencia por JDBC."),
 P("Escenario +1","H2x"),P("Una partida recorre registro/unión, confirmación, inicio, dado/movimiento, abandono cuando aplica y cierre con estadísticas."),
 P("5. Matriz de reutilización","H1x"),
 P("No se copió ni modificó código de otra aplicación. Se distingue la referencia visual y las dependencias externas."),
 T([["Elemento","Uso","Tratamiento"],["Storyboard Figma","Referencia visual","Traducido a Swing."],
    ["Java Swing / Java SE","UI, TCP y preferencias","APIs estándar."],
    ["SQLite JDBC 3.54.1.0","Persistencia local","Dependencia sin cambios."],
    ["MySQL Connector/J 26.10.0","MySQL compartido","Dependencia sin cambios."],
    ["Documentos previos","Alcance y flujo","Referencia documental."]],
   [1.5*inch,2.2*inch,3.1*inch],small=True),
 P("El ZIP contiene un JAR porque interfaz, cliente, anfitrión y persistencia forman una aplicación única.","Calloutx"),
 P("6. Casos de prueba y evidencia","H1x"),
 P("La evidencia aportada es VDPJ.mp4, grabado el 19 de noviembre. Es una demostración global; no recibimos marcas de tiempo o capturas separadas. No declaramos una nueva prueba en dos PCs ni MySQL en vivo."),
 T([["Caso","Escenario esperado","Evidencia","Estado"],
    ["CP-CU-01","Registrar, crear sala y unir segundo equipo.",Paragraph(f'<link href="{DRIVE}" color="#2C6EAB"><u>Video Drive</u></link><br/>VDPJ.mp4',S["CellSmall"]),"Según demo."],
    ["CP-CU-02","Sala lista; anfitrión inicia y todos ven tablero.",Paragraph(f'<link href="{DRIVE}" color="#2C6EAB"><u>Video Drive</u></link><br/>VDPJ.mp4',S["CellSmall"]),"Según demo."],
    ["CP-CU-03","Lanzar, mover y sincronizar.",Paragraph(f'<link href="{DRIVE}" color="#2C6EAB"><u>Video Drive</u></link><br/>VDPJ.mp4',S["CellSmall"]),"Según demo."],
    ["CP-CU-04","Confirmar abandono y actualizar el estado.",Paragraph(f'<link href="{DRIVE}" color="#2C6EAB"><u>Video/código</u></link><br/>RoomServer',S["CellSmall"]),"Sin marca temporal."],
    ["CP-CU-05","Terminar con ganador y consultar estadísticas.",Paragraph(f'<link href="{DRIVE}" color="#2C6EAB"><u>Video/código</u></link><br/>Database',S["CellSmall"]),"MySQL no probado en vivo."]],
   [.7*inch,2.25*inch,1.45*inch,1.7*inch],small=True,pad=3),
 P("Para comprobar MySQL, iniciar partida con PARCHIS_DB_URL hacia el servidor y consultar profiles, games, game_players y game_events.","Calloutx"),
 ]

story += [PageBreak(),P("7. Cómo ejecutar el juego","H1x"),P("Requisitos","H2x"),
 P("Windows 10/11; JDK/JRE 17+; dos a cuatro equipos en la misma LAN; acceso privado en firewall; TCP 5050. Para compartir datos, un MySQL 8 accesible a los equipos."),
 P("Arrancar una partida","H2x"),
 P("1. Ejecutar java -jar parchis-lan-1.0.1.jar. 2. Anfitrión crea sala y comparte IPv4, puerto y código. 3. Los demás se unen y confirman estado. 4. Anfitrión inicia. 5. En cada turno, lanzar y mover una ficha habilitada. 6. Consultar Historial."),
 P("Persistencia MySQL","H2x"),
 P("SQLite es la opción predeterminada. Crear la base y el usuario de aplicación:"),
 Preformatted("CREATE DATABASE parchis CHARACTER SET utf8mb4;\nCREATE USER 'parchis_app'@'%' IDENTIFIED BY 'CAMBIA_ESTA_CLAVE';\nGRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER\n  ON parchis.* TO 'parchis_app'@'%';",S["Codex"]),
 P("Configurar en cada PC que utilizará la base compartida:"),
 Preformatted("$env:PARCHIS_DB_URL='jdbc:mysql://IP_SERVIDOR:3306/parchis?serverTimezone=UTC'\n$env:PARCHIS_DB_USER='parchis_app'\n$env:PARCHIS_DB_PASSWORD='CAMBIA_ESTA_CLAVE'\njava -jar parchis-lan-1.0.1.jar",S["Codex"]),
 P("La app crea las tablas. Esquema de referencia: src/main/resources/schema-mysql.sql. Quitar PARCHIS_DB_URL vuelve a SQLite, en %LOCALAPPDATA%\\Parchis\\parchis.db."),
 P("NetBeans y Maven","H2x"),
 P("NetBeans abre el directorio como proyecto Maven mediante pom.xml; run.bat compila con JDK 17+. El código se compiló con compatibilidad Java 17 y el JAR se abrió. mvn no está instalado aquí. Tampoco había servidor MySQL activo, así que su integración no se validó en vivo durante esta sesión.","Calloutx"),
 P("8. Integrante y asignación","H1x"),
 P("Los documentos identifican a Jorge Alberto Murrieta Acedo, responsable de integración general y CU-01 a CU-05. No se encontraron otros nombres en los artefactos disponibles."),
 P("9. Artefactos y enlaces","H1x"),L("Repositorio GitHub · parchis-lan",REPO),
 L("Storyboard Figma · PARCHIS-ST-JM",FIGMA),L("Evidencia en Drive · VDPJ.mp4",DRIVE),
 P("Acompañan este reporte: Reporte_Final_Parchis.pdf, Modelo_Parchis_Final.mdj y JARs_Parchis.zip. El repositorio incluye código, Maven, esquema MySQL y avisos de terceros."),
 P("Referencias internas","H2x"),P("README.md; DIAGRAMACDU.pdf; Storyboard-Equipo-JM.pdf; RoomServer.java; GameModel.java; Database.java; schema-mysql.sql; pom.xml."),
 HRFlowable(width="100%",thickness=1,color=TEAL,spaceBefore=7,spaceAfter=7),P("Fin del informe","Smallx")]

doc=SimpleDocTemplate(str(PDF),pagesize=letter,rightMargin=.68*inch,leftMargin=.68*inch,
                      topMargin=.70*inch,bottomMargin=.65*inch,title="PARCHÍS LAN - Proyecto final",
                      author="Jorge Alberto Murrieta Acedo",subject="Arquitectura, casos de uso y ejecución")
doc.build(story,onFirstPage=footer,onLaterPages=footer)

md=f"""# PARCHÍS LAN — Proyecto final

**Informe técnico, arquitectura, casos de uso y evidencia**  
ITSON · Arquitectura de Software · 4 de diciembre de 2026  
Integrante identificado: Jorge Alberto Murrieta Acedo · Versión 1.0.1

## Enlaces
- Repositorio: {REPO}
- Storyboard: {FIGMA}
- Video VDPJ.mp4 (19 de noviembre): {DRIVE}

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
- CP-CU-01: registro, sala y unión — [video Drive]({DRIVE})
- CP-CU-02: inicio con jugadores listos — [video Drive]({DRIVE})
- CP-CU-03: dado, movimiento y sincronización — [video Drive]({DRIVE})
- CP-CU-04: abandono y actualización — [video/código]({DRIVE})
- CP-CU-05: cierre, ganador e historial — [video/código]({DRIVE})

## Ejecución
Windows 10/11, JDK/JRE 17+, 2–4 equipos LAN, firewall privado, TCP 5050. En el anfitrión se crea sala y se comparte IPv4/puerto/código; otros se unen, confirman y el anfitrión inicia.

MySQL 8 opcional: crear base parchis y usuario; configurar PARCHIS_DB_URL, PARCHIS_DB_USER y PARCHIS_DB_PASSWORD en los equipos. La app crea las tablas de src/main/resources/schema-mysql.sql. Quitar PARCHIS_DB_URL usa SQLite en %LOCALAPPDATA%\\Parchis\\parchis.db.

NetBeans abre como proyecto Maven por pom.xml; run.bat compila con JDK 17+. Se compiló con compatibilidad Java 17 y el JAR se abrió. Maven no está instalado y no había MySQL activo, así que MySQL no se validó en vivo.

## Integrante
Jorge Alberto Murrieta Acedo: integración general y CU-01 a CU-05. No se encontraron otros nombres en los artefactos disponibles.
"""
MD.write_text(md,encoding="utf-8")
print(f"PDF={PDF} ({PDF.stat().st_size} bytes)")
print(f"Markdown={MD} ({MD.stat().st_size} bytes)")

