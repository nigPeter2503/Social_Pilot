package com.socialpilot.app.core;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import com.google.gson.*;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.secret.*;
import java.io.File;
import java.security.KeyStore;

/** No Room open/migration, Channel restore/cleanup or credential serialization on old installs. */
final class MetricInventory {
    static JsonObject read(Context context) throws Exception {
        File path = context.getDatabasePath("socialpilot.db");
        if (!path.isFile()) throw new IllegalStateException("Existing socialpilot.db required");
        JsonObject report = new JsonObject();
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(path.getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
            report.addProperty("appDatabaseVersion", db.getVersion());
            JsonArray rows = new JsonArray();
            try (Cursor c = db.rawQuery("SELECT channelId,platform,connectionRevision,status,graphApiVersion,"
                    + "effectiveExpiresAtMillis,scopesJson,capabilitiesJson,credentialRef,credentialRevision FROM channels", null)) {
                KeyStore keys = KeyStore.getInstance("AndroidKeyStore"); keys.load(null);
                boolean hasKey = keys.containsAlias("socialpilot.secret.social.v1");
                EncryptedSecretStore secrets = new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN);
                while (c.moveToNext()) {
                    JsonObject row = new JsonObject();
                    row.addProperty("channelId", c.getString(0)); row.addProperty("platform", c.getString(1));
                    row.addProperty("revision", c.getLong(2)); row.addProperty("connectionStatus", c.getString(3));
                    row.addProperty("apiVersion", c.getString(4));
                    Long expiry = c.isNull(5) ? null : c.getLong(5);
                    row.addProperty("expiresAtMillis", expiry);
                    row.add("grantedScopes", JsonParser.parseString(c.getString(6)));
                    // Capability reason text is deliberately excluded from the report.
                    JsonElement capabilityPayload = JsonParser.parseString(c.getString(7));
                    JsonArray capabilityValues = capabilityPayload.isJsonArray() ? capabilityPayload.getAsJsonArray()
                            : capabilityPayload.getAsJsonObject().getAsJsonArray("capabilities");
                    for (JsonElement element : capabilityValues) {
                        JsonObject cap = element.getAsJsonObject();
                        String operation = cap.get("operation").getAsString();
                        if ("READ_FOLLOWER_COUNT".equals(operation) || "READ_POST_METRICS".equals(operation))
                            row.add(operation, cap.get("availability"));
                    }
                    SecretRead.Status status = c.isNull(8) ? SecretRead.Status.MISSING : SecretRead.Status.UNREADABLE;
                    if (hasKey && !c.isNull(8)) {
                        SecretRead secret = secrets.read(SecretRef.parse(c.getString(8)));
                        status = secret.status;
                        if (status == SecretRead.Status.SUCCESS) {
                            try {
                                JsonObject value = JsonParser.parseString(secret.value).getAsJsonObject();
                                if (!secret.revision.equals(c.getString(9)) || !value.has("accessToken")
                                        || value.get("accessToken").getAsString().trim().isEmpty()) status = SecretRead.Status.UNREADABLE;
                            } catch (RuntimeException malformed) { status = SecretRead.Status.UNREADABLE; }
                        }
                    }
                    row.addProperty("credentialStatus", status.name());
                    row.addProperty("connected", "CONNECTED".equals(c.getString(3)) && status == SecretRead.Status.SUCCESS
                            && (expiry == null || expiry > System.currentTimeMillis()));
                    rows.add(row);
                }
            }
            report.add("channels", rows);
            JsonObject roots = new JsonObject();
            for (String table : new String[] {"drafts", "channels", "channel_secret_cleanup", "briefs",
                    "brief_sources", "brief_targets", "content_versions", "version_approvals",
                    "published_posts", "comments", "comment_queries", "comment_membership",
                    "publish_jobs", "publish_request_keys"}) {
                try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
                    c.moveToFirst(); roots.addProperty(table, c.getLong(0));
                }
            }
            report.add("rootCounts", roots);
            JsonArray postsByChannel = new JsonArray();
            try (Cursor c = db.rawQuery("SELECT channelId, COUNT(*) FROM published_posts GROUP BY channelId", null)) {
                while (c.moveToNext()) {
                    JsonObject row = new JsonObject();
                    row.addProperty("channelId", c.getString(0));
                    row.addProperty("posts", c.getLong(1));
                    postsByChannel.add(row);
                }
            }
            report.add("publishedPostsByChannel", postsByChannel);
            try (Cursor c = db.rawQuery("SELECT count(*) FROM publish_jobs WHERE state IN ('QUEUED','DISPATCHING','PUBLISHED_URL_PENDING')", null)) {
                c.moveToFirst(); report.addProperty("pendingPublishJobs", c.getInt(0));
            }
        }
        return report;
    }
}
