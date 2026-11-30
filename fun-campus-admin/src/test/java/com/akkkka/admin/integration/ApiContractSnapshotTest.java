package com.akkkka.admin.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接口契约快照测试：保证 schemas/openapi.json 与当前代码生成的接口一致。
 * <p>
 * 失败时：启动后端并执行 {@code scripts/fc.ps1 api:update}，把快照与代码一起提交。
 * 归一化规则与 tools/api/normalize.mjs 保持一致：对象键排序、忽略 servers。
 */
// 必须与生产一致地开启 SmartJob 自动配置，否则 /backend/job/** 不会出现在接口文档里，
// 快照就会比真实接口少一批（本测试第一次运行就踩到了）。用超长 init-delay 避免测试期间真的跑任务。
@SpringBootTest(properties = {
        "smart.job.enabled=true",
        "smart.job.init-delay=3600",
        "smart.job.db-refresh-enabled=false"
})
@AutoConfigureMockMvc
@DisplayName("接口契约快照")
class ApiContractSnapshotTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Resource
    private MockMvc mockMvc;

    @Test
    @DisplayName("schemas/openapi.json 与 /v3/api-docs 一致")
    void snapshotMatchesLiveApiDocs() throws Exception {
        Path snapshotPath = Path.of(System.getProperty("user.dir"), "..", "schemas", "openapi.json").normalize();
        Assertions.assertTrue(Files.exists(snapshotPath),
                "缺少接口契约快照：" + snapshotPath + "。请执行 scripts/fc.ps1 api:update");

        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        // 供离线更新快照：node tools/api/export.mjs --from fun-campus-admin/target/openapi-live.json
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target", "openapi-live.json"), body, StandardCharsets.UTF_8);

        JsonNode live = MAPPER.readTree(body);
        JsonNode snapshot = MAPPER.readTree(Files.readString(snapshotPath, StandardCharsets.UTF_8));

        String liveCanonical = MAPPER.writeValueAsString(canonical(live));
        String snapshotCanonical = MAPPER.writeValueAsString(canonical(snapshot));

        if (!liveCanonical.equals(snapshotCanonical)) {
            int livePaths = live.path("paths").size();
            int snapshotPaths = snapshot.path("paths").size();
            Assertions.fail("接口契约与服务端不一致（服务端 " + livePaths + " 个 path，快照 " + snapshotPaths
                    + " 个）。若为有意变更，请执行 scripts/fc.ps1 api:update 并提交 schemas/openapi.json；"
                    + "若为误改，请还原代码。");
        }
    }

    /**
     * 递归排序对象键并去掉 servers，与服务端无关的易变信息不影响快照。
     */
    private static JsonNode canonical(JsonNode node) {
        if (node.isObject()) {
            ObjectNode out = JsonNodeFactory.instance.objectNode();
            List<String> names = new ArrayList<>();
            node.fieldNames().forEachRemaining(names::add);
            Collections.sort(names);
            for (String name : names) {
                if ("servers".equals(name)) {
                    continue;
                }
                out.set(name, canonical(node.get(name)));
            }
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            node.forEach(child -> out.add(canonical(child)));
            return out;
        }
        return node;
    }
}
