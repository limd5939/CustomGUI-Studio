import dev.customgui.api.DynamicListApi;
import java.util.List;
import java.util.Map;

/** Forge server addon sample; register on startup and close at shutdown. In-memory demo only. */
public final class DemoAddon {
    private DynamicListApi.Registration registration;
    private final Map<java.util.UUID, Integer> progress = new java.util.HashMap<>();

    public void enable() {
        registration = DynamicListApi.register("example:quests", context -> List.of(new DynamicListApi.Row("wood", "나무 모으기",
            "예제 진행도 " + progress.getOrDefault(context.playerId(), 0) + "/5", "minecraft:oak_log", Map.of("progress", progress.getOrDefault(context.playerId(),
            0) + "/5")), new DynamicListApi.Row("explore", "탐험", "선택 예시", "minecraft:compass")), (context, row) -> {
            // Same player and latest server data are provided; this is not an actual quest reward.
            if (row.id().equals("wood")) {
                progress.compute(context.playerId(), (id, old) -> Math.min(5, (old == null ? 0 : old) + 1));
                return DynamicListApi.ClickResult.ok("예제 진행도 변경", true);
            }
            return DynamicListApi.ClickResult.ok("선택: " + row.title(), false);
        });
    }

    public void disable() {
        if (registration != null)
            registration.close();
        registration = null;
        progress.clear();
    }
}
