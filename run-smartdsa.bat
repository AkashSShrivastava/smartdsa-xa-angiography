@echo off
rem Starts SmartDSA. Optional argument: DICOM folder or file to open.
set JAR=%~dp0smartdsa-app\target\smartdsa.jar
if not exist "%JAR%" (
  echo smartdsa.jar not found. Build first:  mvn clean package
  exit /b 1
)
set JAVA_EXE=java
if defined JAVA_HOME set JAVA_EXE=%JAVA_HOME%\bin\java
"%JAVA_EXE%" -Xmx4g -jar "%JAR%" %*
