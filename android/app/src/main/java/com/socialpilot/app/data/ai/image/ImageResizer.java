package com.socialpilot.app.data.ai.image;

import com.socialpilot.app.domain.agent.ImageSpec;

/** Turns a provider image into the exact output size of a channel preset. Call from a worker. */
public interface ImageResizer {
    /** Scales both axes equally and crops the excess around the centre. Never stretches. */
    byte[] fit(byte[] png, ImageSpec spec);
}
