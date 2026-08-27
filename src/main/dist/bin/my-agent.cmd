@echo off
setlocal EnableExtensions EnableDelayedExpansion
set APP_HOME=%~dp0..
set JAVA_CMD=java
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
set JVM_OPTIONS_FILE=%APP_HOME%\config\jvm-options.properties
set JVM_MEMORY_PROFILE=UNLIMITED
if exist "%APP_HOME%\my-agent.properties" (
  for /F "usebackq tokens=1,* delims==" %%A in ("%APP_HOME%\my-agent.properties") do (
    if "%%A"=="jvmMemoryProfile" set JVM_MEMORY_PROFILE=%%B
  )
)
set JVM_MEMORY_OPTS=
set JVM_COMMON_OPTS=
rem 从发行配置中加载共享的 JVM 策略，使打包脚本与
rem 命令行启动器在内存配置文件变更时不会各自为政。
if exist "%JVM_OPTIONS_FILE%" (
  for /F "usebackq tokens=1,* delims==" %%A in ("%JVM_OPTIONS_FILE%") do (
    if "%%A"=="common" set JVM_COMMON_OPTS=%%B
    if "%%A"=="profile.!JVM_MEMORY_PROFILE!" set JVM_MEMORY_OPTS=%%B
  )
)
rem 将 JavaFX 平台 jar 保留在 module path 上，以避免未命名模块警告。
set FX_MODULE_PATH=
for %%J in ("%APP_HOME%\lib\javafx-*-*-*.jar") do (
  if exist "%%~fJ" (
    if defined FX_MODULE_PATH (
      set "FX_MODULE_PATH=!FX_MODULE_PATH!;%%~fJ"
    ) else (
      set "FX_MODULE_PATH=%%~fJ"
    )
  )
)
for %%F in ("%APP_HOME%\my-agent-*.jar") do (
  if defined FX_MODULE_PATH (
    set "APP_CLASSPATH=%%~fF"
    for %%D in ("%APP_HOME%\lib\*.jar") do (
      if /I not "%%~nD"=="javafx-base" if /I not "%%~nD"=="javafx-graphics" if /I not "%%~nD"=="javafx-controls" (
        echo %%~nxD | findstr /B /I "javafx-" >nul
        if errorlevel 1 set "APP_CLASSPATH=!APP_CLASSPATH!;%%~fD"
      )
    )
    "%JAVA_CMD%" %JVM_COMMON_OPTS% %JVM_MEMORY_OPTS% -Djavafx.cachedir="%APP_HOME%\.openjfx-cache" --module-path "!FX_MODULE_PATH!" --add-modules javafx.base,javafx.controls,javafx.graphics --enable-native-access=javafx.graphics -classpath "!APP_CLASSPATH!" com.myagent.myagent.Launcher %*
  ) else (
    "%JAVA_CMD%" %JVM_COMMON_OPTS% %JVM_MEMORY_OPTS% -jar "%%F" %*
  )
  exit /b %ERRORLEVEL%
)
echo Cannot find my-agent jar in %APP_HOME%
exit /b 1
