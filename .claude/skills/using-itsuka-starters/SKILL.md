---
name: using-itsuka-starters
description: Use when a downstream project integrates or configures itsuka-* Spring Boot starters (Gradle/Maven): adding starter dependencies, writing application.yml, using Response/MyBatis-Plus/Redis/Dict/MinIO/Mail/Security/@LogRecord/Flyway APIs, or debugging starter startup and runtime issues.
---

# 在下游项目中使用 itsuka-* Starters

## 快速接入

- 坐标：`org.itsuka:itsuka-<name>-spring-boot-starter:<version>`（当前 `1.1.0`）。从团队 Nexus 解析，或本仓库执行 `./gradlew publishToMavenLocal` 后在下游加 `mavenLocal()`。
- 基线：Java 21、Spring Boot 4.2.1（Boot 4.0.x 也可用，消费方 Boot BOM 优先于 starter 的 managed 版本）。
- `itsuka-gateway` 是独立网关应用，不是业务服务引入的 starter。

Gradle 示例（Maven 用同样的 `groupId/artifactId/version`）：

```groovy
repositories { mavenLocal(); maven { url = uri("<团队 Nexus>") }; mavenCentral() }

dependencies {
    implementation 'org.itsuka:itsuka-web-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-mybatis-plus-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-redis-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-security-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-log-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-flyway-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-dict-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-file-spring-boot-starter:1.1.0'
    implementation 'org.itsuka:itsuka-mail-spring-boot-starter:1.1.0'
    // 自己写 SecurityFilterChain 时必须显式引入（security starter 以 runtime scope 传递它）
    implementation 'org.springframework.boot:spring-boot-starter-security'
    runtimeOnly 'com.mysql:mysql-connector-j'
}
```

| Starter | 提供的主要能力 | 必须/按需配置 |
|---|---|---|
| `itsuka-spring-boot-starter` | `Response`/`Result`、`ServiceException`、`LoginUser`、Jackson Long→string、`JacksonDeepCopier` | 通常被其它 starter 传递引入 |
| `itsuka-web-spring-boot-starter` | `GlobalExceptionHandler`、`WebHelper`、`PageParam`/`PageResult`、`@Desensitize`、`RestTemplate`、`@Rest/@RestProxy` | `itsuka.web.*` 可选 |
| `itsuka-mybatis-plus-spring-boot-starter` | MP 自动配置、分页、`BaseDomain`、`CustomMapper`、自动填充、数据权限、`PageUtil`、`MybatisPlusHelper` | 自己配 `spring.datasource.*`、`@MapperScan`；用 `MybatisPlusHelper.doQuery` 需 `mybatis-plus.global-config.enable-sql-runner: true` |
| `itsuka-redis-spring-boot-starter` | JSON 序列化的 `RedisTemplate`/`StringRedisTemplate`、响应式模板、`@DbSwitch`、Spring Cache | `spring.data.redis.*`；`spring.cache.type=redis` 时设 `itsuka.cache.ttl`（秒） |
| `itsuka-dict-spring-boot-starter` | `DictCacheManager`、`@DictModel`/`@DictField`、响应体自动翻译、数据库自动加载 | `itsuka.dict.enable` 默认开；**必须设 `itsuka.dict.cacheType: LOCAL` 或 `REDIS`**（或自备 `DictCacheManager` Bean）；`autoLoad` 默认关 |
| `itsuka-file-spring-boot-starter` | `MinioClient`、`MinioStorageClient` | 必配 `itsuka.minio.url/access-key/secret-key`，`bucket-name` 可选 |
| `itsuka-mail-spring-boot-starter` | `JavaMailSender`、`MailSender`、邮件模板、主流邮箱预设 | `itsuka.mail.*`；模板需额外引入 `org.freemarker:freemarker` 并设 `itsuka.mail.template.enabled=true` |
| `itsuka-security-spring-boot-starter` | `TokenProvider`(JWT)、`TokenBlacklistManager`、`BCryptPasswordEncoder`、`AccessControlManager`、`SecurityToolkit` | 配 `itsuka.security.jwt.secret` 等；**不自动装配 SecurityFilterChain**，需自己实现过滤器和链 |
| `itsuka-log-spring-boot-starter` | `@LogRecord`、SpEL 模板、JDBC/SLF4J 存储、`OperationLogQueryService`、自动建表 | 有 `DataSource` 即可用；MySQL 表名默认 `itsuka_operation_log` |
| `itsuka-flyway-spring-boot-starter` | 多路径独立 Flyway 迁移流与历史表 | 配 `itsuka.flyway.sources[]`；默认禁用 Boot 原生 Flyway |

## 最小 application.yml

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/demo
    username: demo
    password: ${DB_PASSWORD}
  data:
    redis:
      host: localhost
      port: 6379
  cache:
    type: redis            # 可选

mybatis-plus:
  global-config:
    enable-sql-runner: true

itsuka:
  dict:
    enable: true
    cacheType: LOCAL       # LOCAL 或 REDIS（REDIS 需已接入 redis starter）
  minio:
    url: https://minio.example.com
    access-key: ${MINIO_ACCESS_KEY}
    secret-key: ${MINIO_SECRET_KEY}
    bucket-name: demo
  mail:
    from: noreply@example.com
    from-name: Demo
    provider: QQ           # GENERIC/GMAIL/OUTLOOK/QQ/NETEASE_163/NETEASE_126/WECHAT_WORK/ALIYUN
    smtp:
      username: ${MAIL_USER}
      password: ${MAIL_PASSWORD}   # 或 authorization-code
    template:
      enabled: true
  security:
    jwt:
      secret: ${JWT_SECRET}   # 至少 256 bit，务必覆盖默认值
      expiration: 24h
      issuer: demo
  log:
    enabled: true
    storage: jdbc            # jdbc | slf4j
    auto-init-schema: true
  flyway:
    sources:
      - name: order
        location: classpath:db/migration/order
      - name: user
        location: classpath:db/migration/user
        table: flyway_user_history
```

## 核心用法

```java
// 统一响应与异常（GlobalExceptionHandler 会转成 Response 信封）
return Response.success(data);
throw ServiceException.create(HttpStatus.BAD_REQUEST, "库存不足");

// MyBatis-Plus：实体继承 BaseDomain，Mapper 继承 CustomMapper<T>；启动类加 @MapperScan
Page<Item> page = itemMapper.selectPage(PageUtil.toPage(new PageParam(1L, 10L)), null);
PageResult<Item> result = PageUtil.toResult(page);

// 字典：默认 override=true 把原字段替换为标签；override=false 写入 <字段名>Text
@DictModel(prefix = "ORDER")
class OrderVO {
    @DictField(key = "status")
    private String status;
    @DictField(key = "status", override = false)
    private String statusCode;
    private String statusCodeText; // override=false 时自动填充
}
dictCacheManager.put("ORDER:status:1", "待支付"); // 响应处理查找 key：[prefix:]key:字段值

// 操作日志：普通 SpEL 用 {{#expr}}，自定义函数用 {FUNC{#expr}}；#_ret/#_errorMsg 可用
@LogRecord(success = "创建订单 {{#orderNo}}", fail = "创建订单失败：{{#_errorMsg}}",
           bizNo = "{{#orderNo}}", type = "ORDER")
public void createOrder(String orderNo) { ... }

// 安全：注入 TokenProvider / TokenBlacklistManager；在自建 JWT 过滤器中校验并放入 SecurityContext
String token = tokenProvider.generateAccessToken(loginUser);
String username = tokenProvider.getUsernameFromToken(token);
tokenBlacklistManager.addToBlacklist(token);

// 文件、邮件、Redis
minioStorageClient.uploadFile("orders/1.pdf", multipartFile);
minioStorageClient.getPresignedUrl("orders/1.pdf", 60, TimeUnit.SECONDS);
mailSender.sendTemplate(to, "欢迎", "welcome.ftl", Map.of("name", "alice"));
redisTemplate.opsForValue().set("cache:key", new HashMap<>(Map.of("a", 1)));
```

- MinIO 必配 `url/access-key/secret-key`，`bucket-name` 可选；不配 `bucket-name` 时，不带 bucket 参数的 `MinioStorageClient` 重载会自动使用名为 `default` 的桶。
- 模板邮件放在 `src/main/resources/templates/mail/`，文件名相对该目录（默认后缀 `.ftl`，可用 `itsuka.mail.template.prefix/suffix` 调整）；`provider` 非 `GENERIC` 时自动补全 host/port/tls（如 QQ/163/Gmail），`GENERIC` 时需手写 `itsuka.mail.smtp.host/port`，`from`/`smtp.username`/密码或授权码按需配置。
- `@LogRecord` 模板里的自定义函数 `{UPPER{#orderNo}}` 由 Spring Bean（实现 `LogRecordFunction`，`functionName()` 返回函数名）自动收集；重名会让启动失败；`executeBefore()=true` 的函数在业务方法执行前求值（可拿到修改前的值）；`{{#_ret}}`、`{{#_errorMsg}}` 和 `-parameters` 编译参数（或位置别名 `#a0`/`#p0`）用于取返回值、异常和参数。
- Redis 序列化是 `RedisSerializer.json()`（带 `@class` 类型信息）：不要把 `Map.of(...)` 等 final 类型直接写入后反序列化，改用可变 `HashMap` 或业务 POJO。
- `@DbSwitch(database = 3)` 可标注在方法上切换 Redis DB（Servlet 单机/哨兵；集群模式不支持）。
- 多 Redis 库缓存：`spring.cache.type=redis` 时设置 `itsuka.cache.ttl: 3600`（秒），或启用 `itsuka.cache.random-ttl.enabled=true` 配套 `base-ttl/float-ttl`；默认 ttl 为 0 会使缓存立即过期。
- `itsuka.security.jwt.*` 默认：`expiration=24h`、`refresh-expiration=7d`、`issuer=itsuka-security`、`audience=itsuka-app`、`prefix=Bearer `；内置默认 `secret` 仅供本地演示，生产必须覆盖。

### 安全 Starter 的正确用法

security starter 提供 Bean 与工具，不创建 HTTP 安全过滤器/登录接口。典型做法（参考 `itsuka-park`）：

1. 引入 `spring-boot-starter-security`，自定义 `SecurityFilterChain`，放行 `itsuka.security.auth.excluded-paths`。
2. 在 JWT 过滤器中从 `Authorization` 头用 `SecurityToolkit.extractToken(...)` 取 token，调用 `TokenProvider.validateToken/isTokenBlacklisted/getUsernameFromToken`，构造 `LoginUser` 放入 `SecurityContextHolder`。
3. 用 `AccessControlManager.isAccessAllowed(path, clientIp, userAgent)` 做路径/IP/UA 黑白名单校验（按需）。
4. `WebHelper.getLoginUser()` 会优先取 SecurityContext 中的 `LoginUser`，否则尝试解析网关透传的 `login_user` 请求头。

`itsuka.security.auth.*`（`excluded-paths`、登录/登出 URL 等）只是配置模型；starter 不自带 JWT 过滤器或 `SecurityFilterChain`，你的过滤器需自己读取配置（`SecurityToolkit.isExcludedPath(path, excludedPaths)` 可辅助判断）并用 `TokenProvider`、`AccessControlManager` 实现校验。

### 字典自动加载注意

- 开启 `itsuka.dict.autoLoad: true` 后启动时直连 `itsuka.dict.datasource.*`（需 `url/username/password/driver-class-name`），查询 `dict` 与 `dict_detail` 表（`dict.name` → `dict_type`，`dict_detail.value` → `dict_code`，`dict_detail.label` → 字典标签）。
- 加载器写入的缓存 key 是 `dict.name + ":" + dict_detail.value`；响应处理查找的是 `[prefix:]key:字段值`。不用 `@DictModel.prefix` 时让 `@DictField.key` 等于 `dict.name` 即可命中；使用 prefix 时需让数据库 `dict.name` 等于 `prefix:key`，或改为手动 `dictCacheManager.put(...)`。
- 方言默认 MySQL；可用 `itsuka.dict.databaseType: mysql|oracle|postgresql` 或自定义 `dialect-class`。

### Flyway 多路径注意

- 配置了 `itsuka.flyway.sources` 后，每个 source 是独立版本流，默认历史表 `flyway_schema_history_<name>`，按配置顺序串行执行；`spring.flyway.*` 通用配置对所有 source 生效。
- 多个 source 共用同一 schema 时需加 `spring.flyway.baseline-on-migrate=true` 与 `spring.flyway.baseline-version=0`：前者避免后续 source 报“非空 schema 无历史表”，后者防止 Flyway 按默认 baseline=1 把各 source 的 `V1` 当作已执行而跳过。已有业务 schema 时按实际版本设置 baseline-version。
- 想退回 Boot 原生单路径：设置 `itsuka.flyway.native-enabled: true` 且不要配置 `sources`（两者同时配置会启动失败）。
- 非 MySQL 数据库需自行引入对应 JDBC 驱动与 Flyway 数据库模块（如 `flyway-database-postgresql`）。

## 常见坑速查

| 现象 | 原因与处理 |
|---|---|
| 引入 security starter 后所有接口 401 | Boot 4.2 默认安全拦截全部端点；自定义 `SecurityFilterChain` 放行登录/文档路径 |
| 编译 `SecurityFilterChain`/`HttpSecurity` 找不到类 | security starter 中 `spring-boot-starter-security` 是 runtime scope，消费方需显式加 compile 依赖 |
| 启动报缺少 `DictCacheManager`/相关 Bean | 未配置 `itsuka.dict.cacheType` 且没有自定义 `DictCacheManager`，设为 `LOCAL`/`REDIS` |
| 字典字段没有翻译 | 缓存 key 与 `[prefix:]key:字段值` 不匹配，或未配置 `cacheType`/缓存为空 |
| `MybatisPlusHelper.doQuery` 报 SqlRunner 未启用/找不到 | `mybatis-plus.global-config.enable-sql-runner: true`；3.5.19 中 `SqlRunner` 在 `com.baomidou.mybatisplus.spring.toolkit.SqlRunner` |
| 启动报 `MinIO URL/access key/secret key must be provided` | `itsuka.minio.*` 必填，或排除对应自动配置 |
| Maven 消费方 MinIO 运行时报 `NoClassDefFoundError: okhttp3/Interceptor` | 旧版 starter 未发布 OkHttp JVM 工件；升级到含 `com.squareup.okhttp3:okhttp-jvm` 的 1.1.0 及以后 |
| `@LogRecord` SpEL 取不到方法参数名 | 编译加 `-parameters`（Boot Maven/Gradle 插件默认已加）；或使用位置别名 `#a0`/`#p0` |
| 操作日志建表失败（PostgreSQL 等） | 内置 DDL 是 MySQL 语法；非 MySQL 设 `itsuka.log.auto-init-schema: false` 并自建表或提供 `schema-location` |
| Flyway 启动报非空 schema 无历史表 | 多 source 共享 schema，补 `spring.flyway.baseline-on-migrate=true` + `baseline-version=0` |
| 消费方升级 Boot 4.2 后构建失败 | 同步把 springdoc 升到 3.3.1、MapStruct 升到 1.7.0；自定义 `StaticApplicationContext` 测试补 BeanDefinition |
| 前端收到的 Long ID 变成 number 丢精度 | 本项目默认 Long→JSON string；前端 TypeScript 一律用 `string`，不要 `Number()` |

## 排查顺序

1. 先确认 starter 版本与依赖树里的 Boot 版本（`./gradlew dependencies` / `mvn dependency:tree`）。
2. 用 `--debug` 或 `ConditionalOnMissingBean` 相关日志确认自动配置是否生效、是否缺少必填配置。
3. 上下文能启动但运行期报错时，优先检查 Redis/MinIO/MySQL 等外部服务与配置项（`itsuka.*`）。
4. 升级 starter 后重新跑消费方测试；本仓库的维护与兼容性验证流程见 skill `developing-itsuka-starters`。
