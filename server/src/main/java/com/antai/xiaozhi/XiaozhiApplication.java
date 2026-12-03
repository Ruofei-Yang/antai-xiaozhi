package com.antai.xiaozhi;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 后端启动类：扫描 controller/service/mapper，加载 application.yml 里的 app.* 配置。
 *
 * 启动顺序：Spring 容器 → 数据源/MyBatis → WebMvcConfig 注册鉴权拦截器 → 端口 8080。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@MapperScan("com.antai.xiaozhi.mapper")
public class XiaozhiApplication {

    /** 进程入口；本地启动时默认读取 application-local.yml。 */
    public static void main(String[] args) {
        SpringApplication.run(XiaozhiApplication.class, args);
    }
}