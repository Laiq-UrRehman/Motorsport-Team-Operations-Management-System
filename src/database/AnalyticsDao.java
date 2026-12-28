package database;

import com.mongodb.client.MongoDatabase;
import java.time.Instant;
import java.util.*;
import org.bson.Document;
import org.bson.conversions.Bson;
import models.*;
import models.PitPerformance;
import static com.mongodb.client.model.Aggregates.*;
import static com.mongodb.client.model.Filters.*;
import static com.mongodb.client.model.Sorts.ascending;

public final class AnalyticsDao {
    private final MongoDatabase mongo;

    public AnalyticsDao(MongoDatabase mongo) {
        this.mongo = mongo;
    }

    public List<PitPerformance> performance(long season, Long team) throws ServiceException {
        try {
            var state = mongo.getCollection("snapshot_state").find(eq("_id", "current")).first();
            if (state == null) throw DatabaseConfig.analyticsUnavailable();
            String batch = state.getString("snapshotId");
            List<Bson> stages = new ArrayList<>();
            stages.add(match(and(eq("snapshotId", batch), eq("seasonId", season), ne("approvedAt", null))));
            stages.add(unwind("$entries"));
            if (team != null) stages.add(match(eq("entries.teamId", team)));
            stages.add(unwind("$entries.stops"));
            stages.add(Document.parse("""
                    {"$group":{"_id":"$entries.teamId","stops":{"$sum":1},
                    "mean":{"$avg":{"$toDecimal":"$entries.stops.durationMs"}},
                    "best":{"$min":"$entries.stops.durationMs"}}}"""));
            stages.add(new Document("$lookup", new Document("from", "teams")
                    .append("localField", "_id").append("foreignField", "teamId")
                    .append("pipeline", List.of(new Document("$match", new Document("snapshotId", batch))))
                    .append("as", "team")));
            stages.add(unwind("$team"));
            stages.add(Document.parse("""
                    {"$project":{"name":"$team.teamName","stops":1,"best":1,"mean":{"$round":["$mean",2]}}}"""));
            stages.add(sort(ascending("mean", "_id")));
            List<PitPerformance> rows = new ArrayList<>();
            for (var doc : mongo.getCollection("races").aggregate(stages)) {
                rows.add(new PitPerformance(season, doc.getLong("_id"), doc.getString("name"),
                        doc.get("stops", Number.class).longValue(), doc.get("mean", org.bson.types.Decimal128.class)
                        .bigDecimalValue().setScale(2), doc.getInteger("best"), state.getDate("refreshedAt").toInstant()));
            }
            return rows;
        } catch (RuntimeException ex) {
            throw DatabaseConfig.analyticsUnavailable();
        }
    }

    public String currentBatch() throws ServiceException {
        try {
            var current = mongo.getCollection("snapshot_state").find(eq("_id", "current")).first();
            return current == null ? null : current.getString("snapshotId");
        } catch (RuntimeException ex) {
            throw DatabaseConfig.analyticsUnavailable();
        }
    }

    public Instant publish(OracleSnapshot source, String previousBatch) throws ServiceException {
        String batch = UUID.randomUUID().toString();
        Bson scope = eq("snapshotId", batch);
        boolean publishing = false;
        try {
            var state = mongo.getCollection("snapshot_state");
            var collections = mongo.listCollectionNames().into(new HashSet<>());
            if (!collections.containsAll(source.collections.keySet()) || !collections.contains("snapshot_state")) {
                throw DatabaseConfig.analyticsUnavailable();
            }
            for (var table : source.collections.entrySet()) {
                var target = mongo.getCollection(table.getKey());
                List<Document> rows = table.getValue();
                for (Document row : rows) row.put("snapshotId", batch);
                if (!rows.isEmpty()) target.insertMany(rows);
                if (target.countDocuments(scope) != rows.size()) throw new IllegalStateException();
            }
            var totals = mongo.getCollection("races").aggregate(List.of(
                    match(and(scope, ne("approvedAt", null))), unwind("$entries"),
                    Document.parse("""
                            {"$group":{"_id":null,"starts":{"$sum":1},"points":{"$sum":{"$cond":[
                              {"$and":[{"$eq":["$entries.resultStatus","CLASSIFIED"]},
                                       {"$lte":["$entries.finishPosition",10]}]},
                              {"$arrayElemAt":[[0,25,18,15,12,10,8,6,4,2,1],"$entries.finishPosition"]},0]}}}}""")
            )).first();
            long starts = totals == null ? 0 : totals.get("starts", Number.class).longValue();
            long points = totals == null ? 0 : totals.get("points", Number.class).longValue();
            if (starts != source.starts || points != source.points) throw new IllegalStateException();

            Date now = new Date();
            var next = new Document("_id", "current").append("snapshotId", batch).append("refreshedAt", now);
            publishing = true;
            if (previousBatch == null) {
                try {
                    state.insertOne(next);
                } catch (com.mongodb.MongoWriteException error) {
                    if (error.getCode() != 11000) throw error;
                    discard(source, scope);
                    throw new ServiceException(ErrorCode.CONFLICT, "Another refresh finished first.");
                }
            } else if (state.replaceOne(and(eq("_id", "current"), eq("snapshotId", previousBatch)),
                    next).getMatchedCount() != 1) {
                discard(source, scope);
                throw new ServiceException(ErrorCode.CONFLICT, "Another refresh finished first.");
            }
            return now.toInstant();
        } catch (RuntimeException ex) {
            if (!publishing) discard(source, scope);
            throw DatabaseConfig.analyticsUnavailable();
        }
    }

    private void discard(OracleSnapshot source, Bson scope) {
        for (String name : source.collections.keySet()) {
            try {
                mongo.getCollection(name).deleteMany(scope);
            } catch (RuntimeException offline) {
                return;
            }
        }
    }
}
