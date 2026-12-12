package com.socialpilot.app.data.remote.social;

/** Test-only result factory beside the trusted provider adapter's package-private constructors. */
public final class ProjectionFollowerFixture {
    private ProjectionFollowerFixture() {}
    /** Canonical POST callback with synthetic values; no provider or HTTP. */
    public static PostResult syntheticPostApi(PostRequest request, long value, long at) {
        var definitions = PostMetricMapping.definitions(request);
        java.util.List<PostResult.MetricSample> samples = new java.util.ArrayList<>();
        for (var definition : definitions) {
            if (definition.measurementKind == PostResult.MeasurementKind.UNVERIFIED)
                throw new IllegalArgumentException("Synthetic success requires a verified raw definition");
            samples.add(new PostResult.MetricSample(request, definition, value, null, at,
                    FollowerResult.Source.API_THAT, "QA_NO_HTTP", false));
        }
        return new PostResult(PostResult.Status.SUCCESS, definitions, samples, null, null, null);
    }
    /** Synthetic API namespace callback for default-binding tests; never a real provider response. */
    public static FollowerResult syntheticApi(FollowerRequest request, long value, long at) {
        FollowerResult.MetricDefinition definition = new FollowerResult.MetricDefinition(request);
        return new FollowerResult(FollowerResult.Status.SUCCESS, definition,
                new FollowerResult.MetricSample(request, definition, value, null, at,
                        FollowerResult.Source.API_THAT, "QA_NO_HTTP"), null, null, null);
    }
    public static FollowerResult result(FollowerRequest request, long value, long at) {
        FollowerResult.MetricDefinition definition = new FollowerResult.MetricDefinition(request);
        return new FollowerResult(FollowerResult.Status.SUCCESS, definition,
                new FollowerResult.MetricSample(request, definition, value, null, at,
                        FollowerResult.Source.MO_PHONG, "FAKE"), null, null, null);
    }
    public static FollowerResult networkFailure(FollowerRequest request, long at) {
        FollowerResult.MetricDefinition definition = new FollowerResult.MetricDefinition(request);
        return new FollowerResult(FollowerResult.Status.FAILURE, definition,
                new FollowerResult.MetricSample(request, definition, null, FollowerResult.MissingReason.NETWORK_ERROR,
                        at, FollowerResult.Source.MO_PHONG, "FAKE"), FollowerResult.Failure.NETWORK_ERROR,
                new com.socialpilot.app.domain.contract.social.SocialError(
                        com.socialpilot.app.domain.contract.social.SocialError.Code.NETWORK_ERROR,
                        com.socialpilot.app.domain.contract.social.SocialError.NextAction.RETRY_WHEN_SAFE), null);
    }
}
