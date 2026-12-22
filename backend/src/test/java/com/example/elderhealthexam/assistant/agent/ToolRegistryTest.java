package com.example.elderhealthexam.assistant.agent;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 角色化工具注册表测试。
 */
class ToolRegistryTest {

    @Test
    @DisplayName("ELDER 与管理员工具定义按角色隔离，医生不可用")
    void shouldFilterToolsByRole() {
        Tool elderTool = new FakeTool("prepareAppointment", Set.of("ELDER"));
        Tool allTool = new FakeTool("searchFaq", Set.of("ELDER", "COMMUNITY_ADMIN", "SYS_ADMIN"));
        Tool adminTool = new FakeTool("prepareDispatchAppointment", Set.of("COMMUNITY_ADMIN", "SYS_ADMIN"));
        ToolRegistry registry = new ToolRegistry(List.of(elderTool, allTool, adminTool));

        List<String> elderNames = registry.definitions("ELDER").stream()
                .map(def -> String.valueOf(((Map<?, ?>) def.get("function")).get("name")))
                .toList();
        assertTrue(elderNames.contains("prepareAppointment"));
        assertTrue(elderNames.contains("searchFaq"));
        assertTrue(!elderNames.contains("prepareDispatchAppointment"));

        List<String> adminNames = registry.definitions("COMMUNITY_ADMIN").stream()
                .map(def -> String.valueOf(((Map<?, ?>) def.get("function")).get("name")))
                .toList();
        assertTrue(adminNames.contains("prepareDispatchAppointment"));
        assertTrue(adminNames.contains("searchFaq"));
        assertTrue(!adminNames.contains("prepareAppointment"));

        assertTrue(registry.definitions("SYS_ADMIN").size() == 2);
        assertTrue(registry.definitions("DOCTOR").isEmpty());

        assertNotNull(registry.get("prepareAppointment", "ELDER"));
        assertNull(registry.get("prepareAppointment", "COMMUNITY_ADMIN"));
        assertNull(registry.get("prepareDispatchAppointment", "ELDER"));
        assertNull(registry.get("searchFaq", "DOCTOR"));
    }

    private static class FakeTool implements Tool {
        private final String name;
        private final Set<String> roles;

        FakeTool(String name, Set<String> roles) {
            this.name = name;
            this.roles = roles;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Set<String> allowedRoles() {
            return roles;
        }

        @Override
        public String description() {
            return "测试工具";
        }

        @Override
        public String label() {
            return "正在测试";
        }

        @Override
        public Map<String, Object> parametersSchema() {
            return Map.of("type", "object", "properties", Map.of(), "required", List.of());
        }

        @Override
        public Object execute(ToolContext context, Map<String, Object> args) {
            return Map.of("ok", true);
        }
    }
}
