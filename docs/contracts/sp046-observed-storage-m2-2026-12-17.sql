-- M2 model contract only; NOT a migration or registered Room schema.
CREATE TABLE observed_attempts (
  attemptId TEXT NOT NULL PRIMARY KEY, -- UUID bền vững do observed admission cấp
  scopeKey TEXT NOT NULL, -- canonical typed tuple của toàn scope bên dưới
  source TEXT NOT NULL CHECK(source IN ('API_THAT','MO_PHONG')),
  platform TEXT NOT NULL, accountType TEXT NOT NULL, accountId TEXT NOT NULL,
  channelId TEXT NOT NULL, connectionRevision INTEGER NOT NULL,
  grantDigest TEXT NOT NULL, providerApiVersion TEXT NOT NULL,
  localPostId TEXT NOT NULL, nativePostId TEXT NOT NULL,
  contractVersion TEXT NOT NULL,
  generation INTEGER NOT NULL, attemptOrder INTEGER NOT NULL,
  startedAt INTEGER NOT NULL, completedAt INTEGER,
  state TEXT NOT NULL CHECK(state IN ('PENDING','COMPLETED','FAILED','CANCELLED','INTERRUPTED','RETIRED')),
  errorCode TEXT, aggregateState TEXT,
  UNIQUE(scopeKey, attemptOrder),
  FOREIGN KEY(channelId) REFERENCES channels(channelId) ON DELETE CASCADE
);
CREATE INDEX index_observed_attempts_scope_started
  ON observed_attempts(scopeKey, startedAt, attemptId);
CREATE INDEX index_observed_attempts_channel_revision
  ON observed_attempts(channelId, connectionRevision, state);

CREATE TABLE observed_metrics (
  attemptId TEXT NOT NULL, definitionId TEXT NOT NULL,
  definitionVersion INTEGER NOT NULL, unit TEXT NOT NULL,
  valueText TEXT, nullReason TEXT,
  leafStatus TEXT NOT NULL CHECK(leafStatus IN ('AVAILABLE','UNAVAILABLE')),
  windowStart INTEGER, windowEnd INTEGER,
  PRIMARY KEY(attemptId, definitionId, definitionVersion),
  CHECK((leafStatus='AVAILABLE' AND valueText IS NOT NULL AND nullReason IS NULL)
     OR (leafStatus='UNAVAILABLE' AND valueText IS NULL AND nullReason IS NOT NULL)),
  CHECK((windowStart IS NULL AND windowEnd IS NULL)
     OR (windowStart IS NOT NULL AND windowEnd IS NOT NULL AND windowEnd>=windowStart)),
  FOREIGN KEY(attemptId) REFERENCES observed_attempts(attemptId) ON DELETE CASCADE
);
CREATE INDEX index_observed_metrics_definition
  ON observed_metrics(definitionId, definitionVersion, unit, attemptId);

CREATE TABLE observed_inputs (
  attemptId TEXT NOT NULL, definitionId TEXT NOT NULL,
  definitionVersion INTEGER NOT NULL, ordinal INTEGER NOT NULL CHECK(ordinal>=0),
  inputKind TEXT NOT NULL, source TEXT NOT NULL, rawChannelId TEXT NOT NULL,
  subjectType TEXT NOT NULL, subjectId TEXT NOT NULL,
  snapshotId TEXT, rawDefinitionId TEXT, rawPeriodKey TEXT,
  collectionId TEXT NOT NULL, sourceAttemptId TEXT,
  sourceRef TEXT NOT NULL, rawDefinitionJson TEXT NOT NULL,
  rawUnit TEXT NOT NULL, measurementKind TEXT NOT NULL,
  valueInteger INTEGER, missingReason TEXT, outcomeJson TEXT,
  observedAt INTEGER NOT NULL, collectedAt INTEGER NOT NULL,
  observedAtBasis TEXT NOT NULL,
  providerPeriodStart INTEGER, providerPeriodEnd INTEGER,
  requestedPeriodStart INTEGER, requestedPeriodEnd INTEGER, periodEvidenceRef TEXT,
  PRIMARY KEY(attemptId, definitionId, definitionVersion, ordinal),
  CHECK((valueInteger IS NULL AND missingReason IS NOT NULL)
     OR (valueInteger IS NOT NULL AND valueInteger>=0 AND missingReason IS NULL)),
  CHECK(collectedAt>=observedAt),
  CHECK((snapshotId IS NULL AND rawDefinitionId IS NULL AND rawPeriodKey IS NULL)
     OR (snapshotId IS NOT NULL AND rawDefinitionId IS NOT NULL AND rawPeriodKey IS NOT NULL)),
  FOREIGN KEY(attemptId,definitionId,definitionVersion)
    REFERENCES observed_metrics(attemptId,definitionId,definitionVersion) ON DELETE CASCADE,
  CHECK(sourceAttemptId IS NOT NULL AND length(sourceAttemptId)>0),
  FOREIGN KEY(source,rawChannelId,subjectType,subjectId,collectionId,sourceAttemptId)
    REFERENCES metric_collection_attempts(source,channelId,subjectType,subjectId,collectionId,attemptId) ON DELETE NO ACTION,
  FOREIGN KEY(snapshotId,rawDefinitionId,rawPeriodKey)
    REFERENCES metric_samples(snapshotId,definitionId,periodKey) ON DELETE NO ACTION
);
CREATE INDEX index_observed_inputs_raw_ref
  ON observed_inputs(snapshotId,rawDefinitionId,rawPeriodKey);
CREATE INDEX index_observed_inputs_collection ON observed_inputs(source,collectionId);

CREATE INDEX index_observed_inputs_raw_attempt ON observed_inputs(source,rawChannelId,subjectType,subjectId,collectionId,sourceAttemptId);
