# LocalLife 本地生活服务平台

## 项目简介
LocalLife 是一个基于 Spring Boot 构建的本地生活服务平台，旨在提供用户、店铺、优惠券、博客、关注等核心功能。项目集成了 Redis 实现缓存、分布式锁、全局唯一ID等功能，并利用 MySQL 存储业务数据。

## 技术栈
- 后端框架: Spring Boot
- 数据库: MySQL
- 缓存/消息队列: Redis
- 持久层框架: Mybatis-Plus
- 其他: Redisson (分布式锁), Lua 脚本 (秒杀优化)

## 主要功能
- 用户管理: 注册、登录、用户信息查询
- 店铺管理: 店铺信息展示、类型分类
- 优惠券功能: 优惠券秒杀、抢购、核销
- 博客社区: 用户发布博客、点赞、评论、关注
- 关注功能: 用户之间相互关注

## 快速开始

### 1. 环境准备
确保您的开发环境中已安装以下软件：
- JDK 1.8 或更高版本
- MySQL 5.7 或更高版本
- Redis 6.0 或更高版本

### 2. 数据库配置
修改 [`application.yaml`](src/main/resources/application.yaml) 文件中的数据库连接信息和 Redis 连接信息。

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/locallife?useSSL=false&serverTimezone=Asia/Shanghai
    username: your_mysql_username
    password: your_mysql_password
  redis:
    host: localhost
    port: 6379
    password: your_redis_password # 如果有密码
```

### 3. 执行建表语句
执行 [`locallife.sql`](src/main/resources/db/locallife.sql) 文件中的 SQL 脚本，创建数据库表结构。

### 4. 启动项目
在 IDE 中运行 [`LocalLifeApplication.java`](src/main/java/com/locallife/LocalLifeApplication.java)

> 项目启动后，默认访问地址为 `http://localhost:8080`