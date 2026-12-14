# 本地部署说明

## 前置

- Docker Desktop Running
- JDK 21、Maven 3.9+、Node 22+

## 启动中间件

```powershell
cd D:\Exchange-Platform
.\scripts\infra-up.ps1
.\scripts\infra-health.ps1
```

## 启动应用（开发）

```powershell
# 终端1
mvn -f backend\pom.xml -pl exchange-gateway spring-boot:run

# 终端2
mvn -f backend\pom.xml -pl exchange-core spring-boot:run

# 终端3
mvn -f matching-engine\pom.xml -pl matching-core spring-boot:run

# 前端
cd frontend\exchange-web; npm install; npm run dev
cd frontend\exchange-admin; npm install; npm run dev
```

## 端口

见 ARCH-007。

## 停止

```powershell
.\scripts\infra-down.ps1
```
