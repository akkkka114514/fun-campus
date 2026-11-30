workspace "fun-campus" "校园第二课堂平台：模块化单体（Spring Boot 3.5）+ Vue 管理端 + uni-app 学生端" {

    model {
        student = person "学生" "报名、签到、查学分"
        operator = person "管理员" "活动审核、退款、数据看板"

        platform = softwareSystem "fun-campus" "模块化单体，依赖只能自上而下（见 docs/architecture.md）" {
            admin = container "fun-campus-admin" "唯一启动模块：AdminApplication / MVC 配置 / 拦截器" "Spring Boot 3.5"
            funcampus = container "fun-campus-funcampus" "校园业务：活动、报名、订单、退款、签到、审核、学分" "Spring Boot 3.5"
            sys = container "fun-campus-system" "后台用户/角色/菜单/权限、通知与消息、数据范围" "Spring Boot 3.5"
            pay = container "fun-campus-support-pay" "支付编排、回调验签、退款、账本、对账、熔断" "Spring Boot 3.5"
            payMock = container "fun-campus-support-pay-mock" "Mock 支付渠道 + 收银台，仅 pay.channel=mock" "Spring Boot 3.5"
            ai = container "fun-campus-support-ai" "AI 助手、RAG、工具调用、SSE" "Spring AI 1.1"
            feature = container "fun-campus-support-feature" "文件（本地/S3）、站内信、帮助文档、代码生成器" "Spring Boot 3.5"
            log = container "fun-campus-support-log" "操作日志、登录日志、变更日志、数据追踪" "Spring Boot 3.5"
            base = container "fun-campus-support-base" "Redis、验证码、防重、加密、脱敏、字典、邮件、定时任务" "Spring Boot 3.5"
            core = container "fun-campus-core" "ResponseDTO、错误码、全局异常、工具类（无业务依赖）" "Spring Boot 3.5"

            adminWeb = container "smart-admin-web" "Vue 3 管理端" "Vue 3 + Vite + Ant Design Vue"
            studentApp = container "fun-campus-app" "学生端" "uni-app 3"

            db = container "MySQL 8.0" "库 fc_portal，迁移走 sql_script/mysql/migrations/" "Database"
            cache = container "Redis" "Sa-Token 会话、缓存、限流、幂等键" "Database"
            llm = container "LLM 服务" "DeepSeek 对话 + 百炼向量（OpenAI 兼容）" "External"
        }

        student -> studentApp "使用"
        operator -> adminWeb "使用"
        studentApp -> admin "HTTPS / OpenAPI"
        adminWeb -> admin "HTTPS / OpenAPI"

        admin -> funcampus "service / port"
        admin -> sys "service / port"
        funcampus -> sys
        funcampus -> pay
        funcampus -> ai
        funcampus -> feature
        funcampus -> log
        funcampus -> base
        funcampus -> core
        sys -> feature
        sys -> log
        sys -> base
        sys -> core
        pay -> feature
        pay -> core
        ai -> base
        feature -> base
        log -> base
        log -> core
        base -> core

        funcampus -> db "MyBatis-Plus"
        sys -> db
        pay -> db
        log -> db
        admin -> cache "Sa-Token"
        base -> cache
        ai -> llm
    }

    views {
        container platform "containers" "整体容器视图" {
            include *
            autoLayout lr
        }

        styles {
            element "Database" {
                shape cylinder
            }
            element "External" {
                background #999999
            }
        }
    }
}
