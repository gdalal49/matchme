package com.matchme.indexing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PgVectorSupportTest {

    @Test
    void formatsFiniteVectorLiteral() {
        String literal = PgVectorSupport.toLiteral(new float[]{0.1f, -0.5f, 1.0f}, 3);
        assertThat(literal).isEqualTo("[0.1,-0.5,1.0]");
    }

    @Test
    void rejectsDimensionMismatch() {
        assertThatThrownBy(() -> PgVectorSupport.toLiteral(new float[]{0.1f, 0.2f}, 512))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("512");
    }

    @Test
    void rejectsNaNOrInfinity() {
        assertThatThrownBy(() -> PgVectorSupport.toLiteral(new float[]{0.1f, Float.NaN}, 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non-finite");
    }
}
