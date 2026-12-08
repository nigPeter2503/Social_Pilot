package com.socialpilot.app.data.remote.social;

/** Test-only result factory beside the trusted provider adapter's package-private constructors. */
public final class ProjectionFollowerFixture {
    private ProjectionFollowerFixture() {}
    public static FollowerResult result(FollowerRequest request, long value, long at) {
        FollowerResult.MetricDefinition definition = new FollowerResult.MetricDefinition(request);
        return new FollowerResult(FollowerResult.Status.SUCCESS, definition,
                new FollowerResult.MetricSample(request, definition, value, null, at,
                        FollowerResult.Source.MO_PHONG, "FAKE"), null, null, null);
    }
}
