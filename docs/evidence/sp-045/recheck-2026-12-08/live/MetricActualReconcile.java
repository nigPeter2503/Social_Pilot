import com.google.gson.*;
import com.socialpilot.app.domain.analytics.AnalyticsCalculator;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.Platform;
import java.nio.file.*;
import java.util.*;

/** Offline replay through the existing compiled consumer arithmetic; never a provider or Room replacement. */
public class MetricActualReconcile {
    static Sample sample(String platform, JsonObject report) {
        JsonObject raw = report.getAsJsonArray("samples").get(0).getAsJsonObject();
        JsonObject definition = raw.getAsJsonObject("definition");
        String id = definition.get("definitionId").getAsString();
        if (!"FOLLOWER_COUNT".equals(definition.get("metricKey").getAsString())
                || !"GAUGE".equals(definition.get("measurementKind").getAsString())
                || !"API_THAT".equals(raw.get("source").getAsString())) throw new IllegalArgumentException("Unverified input semantics");
        Definition metric = new Definition(id, Key.FOLLOWER, Kind.GAUGE, Subject.CHANNEL, "COUNT", List.of());
        ChannelScope scope = new ChannelScope(Platform.valueOf(platform), report.get("channelId").getAsString(), report.get("revision").getAsLong());
        MetricSource provenance = new MetricSource(report.get("snapshotId").getAsString(), report.get("collectionId").getAsString(),
                scope, scope.channelId(), id, EvidenceSource.API_THAT, raw.get("sourceRef").getAsString(),
                raw.get("observedAt").getAsLong(), ObservedAtBasis.valueOf(raw.get("observedAtBasis").getAsString()),
                raw.get("collectedAt").getAsLong(), null, null, raw.get("providerApiVersion").getAsString());
        return new Sample(metric, Subject.CHANNEL, raw.get("value").getAsLong(), null, provenance, null);
    }
    public static void main(String[] args) throws Exception {
        JsonObject t1 = JsonParser.parseString(Files.readString(Path.of(args[1]))).getAsJsonObject();
        JsonObject t2 = JsonParser.parseString(Files.readString(Path.of(args[2]))).getAsJsonObject();
        Sample first = sample(args[0], t1), second = sample(args[0], t2);
        JsonObject actual = new JsonObject();
        Gson json = new GsonBuilder().serializeNulls().create();
        actual.add("delta", json.toJsonTree(AnalyticsCalculator.delta(first, second, false)));
        actual.add("growth", json.toJsonTree(AnalyticsCalculator.delta(first, second, true)));
        actual.addProperty("basis", "Existing AnalyticsCalculator compiled from the SP-045 source; offline replay of exact app readbacks, not production v8 projection binding");
        Files.writeString(Path.of(args[3]), json.toJson(actual));
        System.out.println("Consumer arithmetic replay completed for " + args[0]);
    }
}
