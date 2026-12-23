package com.satyakush.pulseops.service;

import org.junit.jupiter.api.Test;
import com.satyakush.pulseops.realtime.PulseOpsEventPublisher;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class ServiceServiceDuplicateNameTest {
    @Test
    void rejectsDuplicateNameRegardlessOfCaseAndSurroundingWhitespace() {
        InMemoryServiceRepository repository = new InMemoryServiceRepository();
        repository.save(new Service(java.util.UUID.randomUUID(), "payments-api",
                "Payment processing", ServiceStatus.OPERATIONAL));
        PulseOpsEventPublisher publisher = mock(PulseOpsEventPublisher.class);
        ServiceService service = new ServiceService(repository, publisher);

        assertThatThrownBy(() -> service.create("  PAYMENTS-API  ", "Duplicate"))
                .isInstanceOf(DuplicateServiceNameException.class)
                .hasMessage("Service already exists: PAYMENTS-API");
        verifyNoInteractions(publisher);
    }
}
