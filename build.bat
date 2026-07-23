@echo off
set JAVA_HOME=C:\Program Files\Java\jdk-21
set PATH=%JAVA_HOME%\bin;%PATH%
echo Using Java:
java -version
echo.
echo Building EzChestShop2 (all bundled versions: 1.16.5 - 1.21.11)...
mvn clean package -s maven-settings.xml
echo.
if %ERRORLEVEL% EQU 0 (
    echo BUILD SUCCESS!
    echo JAR is at: target\EzChestShop2-2.0.1.jar
) else (
    echo BUILD FAILED!
)
