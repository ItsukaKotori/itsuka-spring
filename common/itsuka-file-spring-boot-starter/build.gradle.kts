dependencies {
    // Spring Boot Web (optional)
    compileOnly("org.springframework:spring-web")

    // MinIO - 使用api确保消费者能访问MinIO类
    api("io.minio:minio")

    // OkHttp 5 是 Kotlin Multiplatform 工件：Gradle 通过模块元数据解析到 okhttp-jvm，
    // 而 Maven 只能拿到空壳 okhttp 工件（运行时报 NoClassDefFoundError: okhttp3/Interceptor）。
    // 显式声明 JVM 工件，保证 Maven 消费者也能正常使用 MinIO 客户端。
    api("com.squareup.okhttp3:okhttp-jvm")

    // 本项目依赖
    api(project(":common:itsuka-spring-boot-starter"))
}
