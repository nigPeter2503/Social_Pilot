'use strict';
const assert = require('node:assert/strict');

/** Offline evidence assessment. User actions/UI values never become provider samples. */
function assess(input) {
    assert.equal(input.postId, '1427548503779474_122117042619532657');
    assert.ok(['MESSENGER_SEND', 'FEED_RESHARE', 'STORY', 'GROUP', 'UNKNOWN'].includes(input.action));
    assert.equal(typeof input.counterChecked, 'boolean');
    assert.equal(typeof input.counterSeen, 'boolean');
    if (input.counterSeen) {
        assert.equal(input.counterChecked, true);
        assert.ok(Number.isSafeInteger(input.displayedCount) && input.displayedCount >= 0);
        assert.ok(['POST_FEED', 'PHOTO_VIEW', 'INSIGHTS', 'UNKNOWN'].includes(input.counterContext));
    } else {
        assert.equal(input.displayedCount, null);
    }
    const uiPositive = input.counterSeen && input.displayedCount > 0;
    return {
        postId: input.postId,
        confirmedAction: input.action,
        counterObservation: input.counterSeen ? 'VISIBLE_COUNTER'
            : input.counterChecked ? 'CHECKED_NO_VISIBLE_COUNTER' : 'NOT_CHECKED',
        observedUiCount: input.counterSeen ? input.displayedCount : null,
        observedUiContext: input.counterSeen ? input.counterContext : 'NOT_OBSERVED',
        positiveUiCounterEstablished: uiPositive,
        positivePostFeedCounterEstablished: uiPositive && input.counterContext === 'POST_FEED',
        messengerSendEstablishesPositivePostShares: false,
        priorPositiveCounterPremiseSupported: uiPositive,
        providerCount: null,
        providerOmissionCauseProven: false,
        available: false,
        createsMeasurement: false,
        newMetaGet: 0,
        reason: input.counterSeen ? 'USER_UI_OBSERVATION_REQUIRES_SAME_OBJECT_PROVIDER_RECONCILIATION'
            : input.counterChecked ? 'UI_CHECKED_NO_VISIBLE_COUNTER_ACTION_IS_NOT_POSITIVE_SHARE_EVIDENCE'
            : 'NO_OBSERVED_COUNTER_ACTION_ALONE_IS_NOT_POSITIVE_SHARE_EVIDENCE'
    };
}
module.exports = {assess};
