@echo off
rem Sobe o PDV com flags de JVM que reduzem o tempo ate a tela de login (medido no ROADMAP.md).
rem TieredStopAtLevel=1: so compilador C1 (subida bem mais rapida; suficiente para o PDV). SerialGC: menos threads/overhead.
set "JAR=%~dp0target\cactus-pdv-1.0-SNAPSHOT.jar"
java %PDV_JAVA_OPTS% -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xshare:auto -jar "%JAR%" %*
