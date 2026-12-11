package com.socialpilot.app.data.remote.social;

/** Test-only result factory beside the trusted provider adapter's package-private constructors. */
public final class ProjectionFollowerFixture {
    private ProjectionFollowerFixture() {}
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
