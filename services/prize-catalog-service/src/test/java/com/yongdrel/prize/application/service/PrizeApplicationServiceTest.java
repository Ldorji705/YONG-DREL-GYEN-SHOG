package com.yongdrel.prize.application.service;

import com.yongdrel.prize.adapter.out.persistence.PrizeEntity;
import com.yongdrel.prize.adapter.out.persistence.PrizeRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PrizeApplicationServiceTest {
    @Test
    void listsOnlyTheCallersOwnPrizes() {
        PrizeRepository repository = mock(PrizeRepository.class);
        PrizeEntity mine = new PrizeEntity();
        when(repository.findByCreatedByOrderByCreatedAtAsc("organizer-a")).thenReturn(List.of(mine));

        assertEquals(List.of(mine), new PrizeApplicationService(repository).findByCreator("organizer-a"));
        verify(repository, never()).findAll();
    }
}
