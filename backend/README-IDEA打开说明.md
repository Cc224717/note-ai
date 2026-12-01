# 用 IntelliJ IDEA 打开 NoteAI 后端（Spring Boot）

本目录 `backend/` 是标准 **Maven + Spring Boot** 工程，结构和截图中的 `big-event` 同类。

## 目录结构

```
backend/
├── pom.xml
├── sql/init.sql                 # MySQL 建库建表+演示数据
├── src/main/java/com/noteai/
│   ├── NoteAiApplication.java   # 启动类（运行这个）
│   ├── controller/
│   ├── entity/
│   ├── mapper/
│   ├── interceptor/
│   ├── config/
│   ├── common/
│   └── utils/
└── src/main/resources/
    ├── application.yml
    └── mapper/NoteMapper.xml
```

## 打开步骤（重要）

1. 打开 **IntelliJ IDEA**
2. **File → Open**，选择文件夹：  
   `D:\大三\软工综合实践\backend`  
   （选 **backend**，不要选外层整个前端项目）
3. 选择 **Open as Project** / 信任 Maven 项目
4. 等待右下角 Maven 依赖下载完成
5. 确认 JDK 为 **17+**（File → Project Structure → Project SDK）

## 配置数据库（对照截图里的 application.yml）

1. 本机启动 **MySQL**
2. 用 Navicat / IDEA Database / 命令行执行：`backend/sql/init.sql`
3. 修改 `src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    username: root
    password: 你的MySQL密码
```

## 启动

- 打开 `NoteAiApplication.java`
- 点击绿色三角形 Run  
- 或右侧 Maven → `note-ai` → Plugins → spring-boot → `spring-boot:run`

启动成功后访问：http://localhost:8080/api/health

演示账号：`admin / 123456`，`alice / 123456`

## 和前端联调

前端 Vite 已代理 `/api` → `http://localhost:8080`  
先启动本后端，再在外层项目运行前端 `npm run dev`。

## 常见问题

| 问题 | 处理 |
|------|------|
| 依赖红字 | 右键 pom.xml → Maven → Reload Project |
| 连不上库 | 检查 MySQL 是否启动、库名 `note_ai`、账号密码 |
| 端口占用 | 改 `server.port` 或关掉占用 8080 的进程 |
