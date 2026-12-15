package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;

public class AgentEventBusTest {
    private static void check(boolean value, String why) {
        if (!value) throw new AssertionError(why);
    }
    public static void main(String[] args) {
        List<String> a = new ArrayList<>(), b = new ArrayList<>();
        AgentEventBus.Listener first = event -> { if (AgentEventBus.belongsTo(event, "A")) a.add(event.payload); };
        AgentEventBus.Listener second = event -> { if (AgentEventBus.belongsTo(event, "B")) b.add(event.payload); };
        AgentEventBus.addListener(first); AgentEventBus.addListener(second);
        AgentEventBus.post("A", "line", "A secret");
        AgentEventBus.post("B", "line", "B secret");
        AgentEventBus.post("", "line", "unscoped");
        check(a.size() == 1 && a.get(0).equals("A secret"), "A receives only A");
        check(b.size() == 1 && b.get(0).equals("B secret"), "B receives only B");
        AgentEventBus.Event[] events = AgentEventBus.recent("A");
        check(events.length == 1 && events[0].payload.equals("A secret"), "scoped history");
        check(AgentEventBus.recent("").length == 0 && !AgentEventBus.belongsTo(events[0], null),
                "unscoped events never match");
        AgentEventBus.removeListener(first);
        AgentEventBus.post("B", "line", "B again");
        check(a.size() == 1 && b.size() == 2, "removing one listener keeps the other");
        AgentEventBus.removeListener(second);
        System.out.println("Agent event bus tests passed");
    }
}
