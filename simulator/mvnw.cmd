@echo off
setlocal
set "PROJECT_DIR=%~dp0"
java -Dmaven.multiModuleProjectDirectory="%PROJECT_DIR%" -classpath "%PROJECT_DIR%\.mvn\wrapper\maven-wrapper.jar" org.apache.maven.wrapper.MavenWrapperMain %*
endlocal
