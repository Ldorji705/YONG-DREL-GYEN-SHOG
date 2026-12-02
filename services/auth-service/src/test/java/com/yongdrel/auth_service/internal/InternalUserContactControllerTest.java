package com.yongdrel.authservice.internal;

import com.yongdrel.authservice.user.AuthUser;
import com.yongdrel.authservice.user.AuthUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InternalUserContactControllerTest {
    private final AuthUserRepository users = mock(AuthUserRepository.class);

    @Test
    void returnsEmailOnlyWithTheInternalKey() {
        UUID id = UUID.randomUUID();
        AuthUser user = mock(AuthUser.class);
        when(user.getId()).thenReturn(id);
        when(user.getEmail()).thenReturn("student@example.test");
        when(users.findById(id)).thenReturn(Optional.of(user));
        var controller = new InternalUserContactController(users, "secret-key");

        assertEquals("student@example.test", controller.contact(id, "secret-key").email());
        assertEquals(HttpStatus.UNAUTHORIZED.value(), assertThrows(ResponseStatusException.class,
                () -> controller.contact(id, "wrong")).getStatusCode().value());
        assertEquals(HttpStatus.UNAUTHORIZED.value(), assertThrows(ResponseStatusException.class,
                () -> controller.contact(id, null)).getStatusCode().value());
    }

    @Test
    void isDisabledWhenNoKeyIsConfigured() {
        var controller = new InternalUserContactController(users, "");
        assertThrows(ResponseStatusException.class, () -> controller.contact(UUID.randomUUID(), ""));
        verifyNoInteractions(users);
    }
}
