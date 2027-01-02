package io.github.trytobeatthemaster.serverplugin.mcp;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class SettlementPlanTest {
    private List<Tool> tools(boolean readOnly) {
        Plugin plugin = (Plugin) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Plugin.class},
            (proxy, method, args) -> null);
        McpConfig config = new McpConfig(Map.of(), "", 0, readOnly, Set.of(), List.of());
        return new ServerTools(plugin, config, null, null, null, null, null).all();
    }

    @Test
    void onlyWritersCanStartGroups() {
        for (boolean readOnly : List.of(true, false)) {
            var tools = tools(readOnly);
            assertTrue(tools.stream().anyMatch(tool -> tool.name().equals("get_group_runs") && tool.readOnly()));
            var lead = tools.stream().filter(tool -> tool.name().equals("lead_group")).findFirst();
            assertEquals(!readOnly, lead.isPresent());
            lead.ifPresent(tool -> {
                assertFalse(tool.readOnly());
                assertEquals(Set.of("goal", "player"), tool.inputSchema().getAsJsonObject("properties").keySet());
                assertEquals(2, tool.inputSchema().getAsJsonArray("required").size());
            });
        }
    }

    @Test
    void changesOnlyWithWriteAccess() {
        for (boolean readOnly : List.of(true, false)) {
            var tools = tools(readOnly);
            assertTrue(tools.stream().anyMatch(tool -> tool.name().equals("get_settlement_plan") && tool.readOnly()));
            var change = tools.stream().filter(tool -> tool.name().equals("change_settlement_plan")).findFirst();
            assertEquals(!readOnly, change.isPresent());
            change.ifPresent(tool -> {
                assertFalse(tool.readOnly());
                var schema = tool.inputSchema();
                assertEquals(Set.of("settlement", "aenderung", "schritte", "grund"), schema.getAsJsonObject("properties").keySet());
                assertEquals(4, schema.getAsJsonArray("required").size());
                assertFalse(schema.get("additionalProperties").getAsBoolean());
            });
        }
    }
}
