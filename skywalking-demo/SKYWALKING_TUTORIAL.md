# SkyWalking 链路追踪完整教程与实战指南

## 一、 SkyWalking 核心概念篇

Apache SkyWalking 是一个开源的可观测平台，专门针对微服务、云原生和基于容器的架构。它提供了分布式追踪、服务网格遥测分析、度量聚合和可视化。

### 1. 核心架构
SkyWalking 技术栈由这三个核心部分组成：
*   **Agent（探针）**：运行在各个分布式服务中，负责收集数据（Trace 链路、Metrics 指标）。对于 Java 程序，它通过 `-javaagent` 以字节码增强的方式无侵入式植入代码，拦截框架层面（如 SpringMVC、MyBatis、Feign 等）的调用并生成 Span。
*   **OAP（Observability Analysis Platform）服务端**：接收 Agent 发送的 Trace 和 Metric 数据。提供流式计算、聚合统计分析，并将结果存储在数据库中（支持 ES、MySQL、H2 等）。
*   **UI 面板**：通过 GraphQL 接口从 OAP 服务器获取数据并展示，供研发排查问题、查看拓扑图和性能看板。

### 2. 核心术语（链路监控通用）
*   **Trace ID**：每一次完整的用户请求（例如下单操作），无论跨越了多少个微服务，都会生成一个全局唯一的 Trace ID。
*   **Span**：跨度。代表请求在某个微服务中的一个小段工作。跨服务调用、访问数据库、向中间件发消息等都是独立的 Span。每个 Span 记录了耗时、执行状态以及操作参数。
*   **Trace Context**：负责在微服务之间（如 HTTP 协议或者 RPC）传递 TraceId 和 SpanId 的元数据。

---

## 二、 Docker 一键部署 SkyWalking 服务端

为了简便实战，我们在本地使用 Docker 部署一个纯净版的 SkyWalking OAP + UI 环境。
*默认使用自带的 H2 内存数据库作为存储（生产环境中应替换为 Elasticsearch）。*

**使用以下 `docker-compose.yml` 启动**：

```yaml
version: '3.8'
services:
  oap:
    image: apache/skywalking-oap-server:9.5.0
    container_name: skywalking-oap
    restart: always
    ports:
      - "11800:11800" # Agent 收集数据的 gRPC 端口
      - "12800:12800" # UI 读取数据的 HTTP 端口
    environment:
      SW_STORAGE: h2 # 测试用，生产用 elasticsearch

  ui:
    image: apache/skywalking-ui:9.5.0
    container_name: skywalking-ui
    depends_on:
      - oap
    links:
      - oap
    restart: always
    ports:
      - "8080:8080" # UI 面板访问端口
    environment:
      SW_OAP_ADDRESS: http://oap:12800
```
*(部署完成后，访问 `http://localhost:8080` 即可看到控制台。)*

---

## 三、 微服务无侵入式接入 SkyWalking

在 Java 环境下接入，**应用本身不需要额外引入任何 maven 依赖**。只需在启动应用时挂载 Agent。

1. **下载 Agent：** 前往官网下载 `skywalking-java-agent`（最好是 8.x 或 9.x 版本压缩包），将解压后的 `skywalking-agent` 文件夹放置在随便一个磁盘目录。
   *(例如：`/Users/username/env/skywalking-agent`)*

2. **核心配置 (`agent.config`)：** 在 `agent/config/agent.config` 中，有两个最重要的参数必须配置：
   *   `agent.service_name`: 当前微服务的名字（如 `user-service` 或 `order-service`）。在 UI 上会按照这个分组。
   *   `collector.backend_service`: 后端 OAP 的地址（如 `127.0.0.1:11800`）。

3. **IDEA 开发环境启动参数配置设置：**
   在 IDEA 中编辑你的 Spring Boot 启动类配置（Run/Debug Configuration -> Modify options -> Add VM options）。输入：
   ```text
   -javaagent:/Users/你的路径/skywalking-agent/skywalking-agent.jar
   -Dskywalking.agent.service_name=你的项目名
   -Dskywalking.collector.backend_service=127.0.0.1:11800
   ```
   *(注：VM 参数会覆盖 config 文件中的同名配置，按项目隔离更灵活。)*

---

![img.png](img.png)


## 四、 进阶：定制化链路（解决非 WEB 链路中断问题）

有些方法（如 `@Scheduled` 的定时任务、线程池内执行的代码）不属于常见框架层面拦截的范畴，默认在链路里是看不到的。此时我们需要引入依赖：

### 1. 引入 Maven 工具包
```xml
<dependency>
    <groupId>org.apache.skywalking</groupId>
    <artifactId>apm-toolkit-trace</artifactId>
    <version>8.16.0</version> <!-- 需与你的 agent 版本尽量保持一致 -->
</dependency>
```

### 2. 使用 `@Trace` 注解监控任意方法
```java
import org.apache.skywalking.apm.toolkit.trace.Trace;
import org.apache.skywalking.apm.toolkit.trace.Tag;

@Service
public class OrderService {
    
    // @Trace 告诉探针：在这里开始一个新的 Span 或加入已有 Trace
    // @Tag 将参数作为标签附加，方便排查时看到单号
    @Trace
    @Tag(key = "orderId", value = "arg[0]") 
    public void processCustomOrderTask(String orderId) {
        // 你的耗时业务逻辑...
    }
}
```

### 3. TraceId 注入 Logback 日志
排查问题离不开日志。拿到 TraceId 去系统里搜才能知道全貌。
在 Logback 配置文件 `logback-spring.xml` 中引入 skywalking appender，即可使用 `%tid` 输出链路 ID。
```xml
<!-- 引入 skywalking 打印的 tid -->
<appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
    <encoder class="ch.qos.logback.core.encoder.LayoutWrappingEncoder">
        <layout class="org.apache.skywalking.apm.toolkit.log.logback.v1.x.TraceIdPatternLogbackLayout">
            <!-- %tid 就是 TraceID 的占位符 -->
            <Pattern>%d{yyyy-MM-dd HH:mm:ss.SSS} [%tid] [%thread] %-5level %logger{36} - %msg%n</Pattern>
        </layout>
    </encoder>
</appender>
```
每次输出日志时，都会包含像 `[TID: ebb60...7284]` 这样的标志，如果没有链路则显示 `[TID: N/A]`。

---

## 五、 实战演习：接下来我们将全套重建的结构

按照本次任务的设计，我们将抛弃旧有的框架，在 `skywalking-demo` 目录下全新创建两个微服务进行调用演示：

*   **infrastructure/oap-docker**：存放 `docker-compose.yml` 发动 SkyWalking 服务端。
*   **services/user-service** (端口 8081)：模拟用户服务。提供 `GET /user/{id}`，此服务将被订单服务调用。
*   **services/order-service** (端口 8082)：模拟业务服务。提供 `GET /order/create`，接收请求后发起内部 HTTP 调用 `user-service`，并在本地模拟长响应和随机异常。

通过对这两者挂载 Java Agent，你可以直观地感受到链路打通并排查链路异常。
