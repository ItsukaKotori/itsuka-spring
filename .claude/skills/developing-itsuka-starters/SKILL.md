---
name: developing-itsuka-starters
description: Use when maintaining the itsuka-spring repo: 新增或修改 itsuka-*-spring-boot-starter / 自动配置、升级 Spring Boot/Spring Cloud/第三方依赖、验证 Gradle/Maven 消费方及 itsuka-park 兼容性、修复 starter 运行期问题或发布到 mavenLocal。
---

# Developing itsuka-spring Starters

## Overview

本仓库是 Java 21 + Gradle 9.9.4（Kotlin DSL）的多模块 Spring Boot starter 库（当前基线 Boot 4.2.1 / Spring Cloud 2026.0.1），通过 `maven-publish` 发布 `org.itsuka:itsuka-*` 工件。`common/` 下有 10 个 starter，另有 `itsuka-gateway`。

修改前先确认版本以根 `build.gradle.kts` 和 `gradle.properties` 为准；工作区通用规则（Jackson 3、Long ID 序列化为字符串、Flyway 开发期规则）见仓库父目录的 `CLAUDE.md`。

## 何时使用

- 新增/修改 `common/itsuka-*` starter、自动配置、工具类或依赖
- 升级根构建管理的 Spring Boot / Spring Cloud / 第三方库版本
- 为 starter bug 补回归测试、做下游消费方兼容性验证
- 发布到 mavenLocal 或 Nexus

## 硬性约束

- **Jackson 3 only**：`tools.jackson.*`，用 `JsonMapper`；禁止 `com.fasterxml.jackson.*` / `ObjectMapper`。
- **Long ID 序列化为 JSON string** 是既定契约，不要破坏。
- **测试**：JUnit Jupiter（Boot 4.2 基线为 JUnit 6，`useJUnitPlatform()`）+ AssertJ；需要新增测试依赖时加 `testImplementation("org.springframework.boot:spring-boot-starter-test")` 和 `testRuntimeOnly("org.junit.platform:junit-platform-launcher")`。
- **不要泄露凭据**：`nexus.properties`（已 gitignore）和 `~/.gradle/gradle.properties` 含密钥，不要打印内容；不要提交它们。
- **不要修改下游工作区**：`../itsuka-park` 有未提交改动，兼容性测试只在 `/tmp` 的副本里做；不要擅自 commit 或执行远程 `publish`，除非用户明确要求。
- **Flyway**：开发环境改动直接改现有迁移脚本，不新建版本；提醒下游改写已应用脚本会导致 checksum 不匹配。

## 修改/新增 Starter

1. 新模块放 `common/itsuka-<name>-spring-boot-starter/`，并在 `settings.gradle.kts` 注册。
2. 包名通常为 `org.itsuka.<domain>`（security 模块是历史遗留 `com.itsuka.security.*`，gateway 为 `com.itsuka.gateway`）；跟随所在模块现有包结构。
3. `build.gradle.kts`：
   - 依赖 `api(project(":common:itsuka-spring-boot-starter"))`
   - 消费方直接使用的类型用 `api`；可选集成（如 web、redis）用 `compileOnly`
   - 依赖的第三方库若只由本仓库统一管理版本，可在模块里写不带版本号，版本集中在根构建
4. 自动配置类用 `@AutoConfiguration` + `@ConditionalOnMissingBean` / `@ConditionalOnProperty`，注册到 `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。需要覆盖 Boot 默认 Bean 的模块另用 `EnvironmentPostProcessor` + `META-INF/spring.factories`（参考 redis/security/web）。
5. 在根 `build.gradle.kts` 的 `moduleDescriptions` 补模块描述；名称以 `itsuka-` 开头的子项目会自动启用发布配置。

## 版本与依赖管理

- BOM 导入与版本 pin 都在根 `build.gradle.kts` 的 `subprojects` → `dependencyManagement`：改 Spring Boot BOM/版本、Spring Cloud BOM、第三方版本都在这里；模块专属库（如 mail/freemarker）在模块构建文件。
- 升级前：用 Maven Central metadata / Gradle Plugin Portal 确认最新**稳定**版（排除 `-M1` 等 milestone），并用 Context7 查迁移与兼容性说明。
- Gradle wrapper 基线是 9.9.4，`gradle-wrapper.properties` 使用华为云镜像且 `networkTimeout=60000`。重跑 `wrapper` 任务会把 timeout 重置为 10000，记得改回；不要用腾讯镜像（返回机器人挑战页而非 zip）。
- KMP 库的 Maven 空壳问题：如 OkHttp 5 的 `okhttp` 在 Maven 中只是元数据 jar，必须像 `itsuka-file-spring-boot-starter` 那样显式发布 JVM 工件 `com.squareup.okhttp3:okhttp-jvm`（版本 5.5.1 在根 `dependencyManagement` 统一管理，模块里写不带版本号的依赖，生成的 POM 会自动带上版本）。

## 构建与测试

```bash
./gradlew build                                                     # 全量构建 + 测试
./gradlew :common:itsuka-dict-spring-boot-starter:test              # 单模块测试
./gradlew publishToMavenLocal                                      # 发布当前版本到 ~/.m2/repository
```

- 无 Docker 时 2 个 `@Testcontainers(disabledWithoutDocker = true)` 的 MySQL IT 显示 skipped，属正常。
- 修 bug 必须加能复现原问题的回归测试（参考 `DictResponseHandlerTest`）。
- 自动配置测试优先用 `ApplicationContextRunner`（参考 flyway/log 模块）；需要真实 web/Redis/JDBC 时用 `@SpringBootTest`。

## 下游兼容性验证（改依赖或修运行期 bug 后必做）

仅本仓库 `./gradlew build` 通过不算完成：凡改动了**发布 POM 的依赖**或**运行期行为**，必须验证发布的 POM/运行期行为（纯测试、注释、文档改动只需 `./gradlew build`）：

1. `./gradlew publishToMavenLocal`，确认 `~/.m2/repository/org/itsuka/<artifact>/<version>/` 下 POM（依赖、版本、scope）与 jar 已更新。
2. **Gradle 消费方**：新建独立项目，`mavenLocal()` + Boot 4.2.1，引用全部 starter 当前版本，跑一组覆盖全部 starter 的冒烟测试（`gradle test`；重新发布后加 `--refresh-dependencies`）。
3. **Maven 消费方**：`spring-boot-starter-parent:4.2.1` + 同一套源码跑 `mvn -B test`；注意 `JAVA_HOME` 设为 JDK 21（本机 mvn 默认可能选到更高版本 JDK）。Maven 不读 Gradle 模块元数据，专门用于抓空壳依赖/缺失依赖。
4. **真实下游**：复制 `../itsuka-park` 到 `/tmp`，只在副本的 `nexus.properties` 把 `itsuka.version` 设为当前版本：
   - 保持 Boot 4.0.3 跑 `./gradlew test` 验证向后兼容；
   - 再复制一份升级 Boot 4.2.1 + springdoc 3.3.1 跑测试。
5. 冒烟覆盖至少包含：Bean 装配、Long→string JSON、`/v3/api-docs`、Flyway 迁移、MyBatis-Plus CRUD/分页/`SqlRunner`、MinIO listBuckets/预签名 URL（可用 JDK `HttpServer` 模拟 S3）、JWT+Redis、字典缓存、`@LogRecord` JDBC、Security CORS `@Bean`。
6. 网关可执行 `java -jar itsuka-gateway/build/libs/itsuka-gateway-<version>.jar --server.port=18888` 启动冒烟，对比升级前 baseline 的端点响应。

## 升级/兼容性陷阱速查

| 症状 | 原因与处理 |
|---|---|
| Maven 消费方 `NoClassDefFoundError: okhttp3/Interceptor` | MinIO 9.0.4 依赖 OkHttp 5 KMP；starter 必须显式发布 `api("com.squareup.okhttp3:okhttp-jvm")`（根构建 pin 5.5.1） |
| MinIO 9 编译错误 | API 变化：`io.minio.Http.Method`、`ListAllMyBucketsResult.Bucket`、`stream(..., -1L)` 的 boxed `Long` |
| `SqlRunner` 找不到 | MyBatis-Plus 3.5.19 移到 `com.baomidou.mybatisplus.spring.toolkit.SqlRunner` |
| springdoc `/v3/api-docs` 返回 500：`[B cannot be cast to [Ljava.lang.Object` | `DictResponseHandler` 需原样放行基本类型数组（`byte[]` 等），已修复并有回归测试 |
| 消费方所有接口 401（Boot 4.2） | Boot 默认安全拦截全部端点；消费方需自定义 `SecurityFilterChain`，且因 security starter 以 runtime scope 发布 `spring-boot-starter-security`，需显式声明该依赖 |
| Security 7.2 下测试报 `NoSuchBeanDefinitionException: CorsConfigurationSource` | 手搓 `StaticApplicationContext.registerSingleton` 无 BeanDefinition；真实 `@Bean` 正常，测试需注册 BeanDefinition |
| Redis `InvalidTypeIdException: missing type id property '@class'` | `RedisTemplate`（`GenericJacksonJsonRedisSerializer`）无法反序列化 final 的 `Map.of()`；升级前就存在，用可变 `HashMap` 即可 |
| 下游 Spring 版本没跟着 starter 变 | 消费方 Boot BOM 优先于 starter 发布的 managed 版本；只有未被 Boot 管理的依赖（MyBatis-Plus、MinIO、springdoc）随 starter 更新 |
| 下游 Boot 4.2 构建失败 | 下游硬编码的 springdoc 2.8.13 / MapStruct 1.6.3 需升到 3.3.1 / 1.7.0 |

## 完成前核对

- [ ] `./gradlew build` 通过（记录真实测试数/失败数）
- [ ] 行为修复带回归测试
- [ ] 改了发布依赖或运行期代码：已 `publishToMavenLocal` 并跑通 Gradle + Maven 消费方（及必要的 `itsuka-park` 副本）
- [ ] 未输出密钥、未改 `../itsuka-park` 原工作区、未擅自提交/远程发布
