package com.sprintel.main.entities;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StatusTest {

    @Test
    void gettersAndSettersRoundTrip() {
        Status status = new Status();
        status.setStatusCode("200");
        status.setStatusDescription("Success");
        status.setStatusDateTime("2024-01-01 00:00:00");
        status.setStatusVersion("1.0.0");

        assertThat(status.getStatusCode()).isEqualTo("200");
        assertThat(status.getStatusDescription()).isEqualTo("Success");
        assertThat(status.getStatusDateTime()).isEqualTo("2024-01-01 00:00:00");
        assertThat(status.getStatusVersion()).isEqualTo("1.0.0");
    }
}
