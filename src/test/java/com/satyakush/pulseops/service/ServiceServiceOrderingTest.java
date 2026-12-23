package com.satyakush.pulseops.service;

import org.junit.jupiter.api.Test;
import com.satyakush.pulseops.realtime.PulseOpsEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ServiceServiceOrderingTest {
    @Test
    void listsServicesInCaseInsensitiveNameOrder() {
        InMemoryServiceRepository repository = new InMemoryServiceRepository();
        repository.save(new Service(java.util.UUID.randomUUID(), "zulu-api", "Zulu", ServiceStatus.OPERATIONAL));
        repository.save(new Service(java.util.UUID.randomUUID(), "Alpha-api", "Alpha", ServiceStatus.OPERATIONAL));
        repository.save(new Service(java.util.UUID.randomUUID(), "beta-api", "Beta", ServiceStatus.DEGRADED));
        ServiceService service = new ServiceService(repository, mock(PulseOpsEventPublisher.class));

        assertThat(service.findAll()).extracting(Service::name)
                .containsExactly("Alpha-api", "beta-api", "zulu-api");
        assertThat(service.findAll(ServiceStatus.DEGRADED)).extracting(Service::name)
                .containsExactly("beta-api");
    }
}
