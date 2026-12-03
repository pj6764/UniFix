UniFix External Libraries (`lib/`)
===================================

Required JAR dependencies included in this directory:
1. `mysql-connector-j-8.3.0.jar` - Official MySQL JDBC Type-4 Driver
2. `jakarta.servlet-api-6.0.0.jar` - Jakarta Servlet 6.0 API for `src/web/`

If `mysql-connector-j-8.3.0.jar` is missing, download it via PowerShell:
  powershell -ExecutionPolicy Bypass -File lib/download_driver.ps1

Or download manually from Maven Central:
- MySQL Connector/J:
  https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/8.3.0/mysql-connector-j-8.3.0.jar
- Jakarta Servlet API:
  https://repo1.maven.org/maven2/jakarta/servlet/jakarta.servlet-api/6.0.0/jakarta.servlet-api-6.0.0.jar

Compile all modules (Swing Desktop + Web Servlets):
  javac -cp "lib/*;src" -d bin src/Main.java src/config/*.java src/exceptions/*.java src/models/*.java src/dao/*.java src/ui/*.java src/web/*.java
