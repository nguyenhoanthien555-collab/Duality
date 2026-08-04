package com.ember.duality.element.resistance.loader;

import com.ember.duality.element.resistance.ResistanceProfile;

@FunctionalInterface
public interface ResistanceProfileProcessor {
    ResistanceProfile process(ResistanceJsonDefinition definition, ResistanceProfile baseProfile);
}
