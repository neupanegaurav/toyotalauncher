@echo off
set JAVA_EXE="C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot\bin\java.exe"
set APP_HOME=%~dp0
set CLASSPATH=%APP_HOME%gradle\wrapper\gradle-wrapper.jar
%JAVA_EXE% -Xmx512m -Dorg.gradle.appname=gradlew -classpath %CLASSPATH% org.gradle.wrapper.GradleWrapperMain %*
