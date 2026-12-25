package com.dentalfront.identity;

import com.dentalfront.generated.api.UsersApi;
import com.dentalfront.generated.model.InvitationDto;
import com.dentalfront.generated.model.NewUserDto;
import com.dentalfront.platform.SignedInUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.SecurityContext;

/** Translates between the API data and the internal data, and holds no other logic. */
public class UserResource implements UsersApi {
    private final UserService service;
    private final SecurityContext security;

    @Inject
    public UserResource(UserService service, @Context SecurityContext security) {
        this.service = service;
        this.security = security;
    }

    @Override
    public InvitationDto inviteUser(NewUserDto dto) {
        return new InvitationDto().link(service.invite(((SignedInUser) security.getUserPrincipal()).ctx(),
                new NewUser(dto.getName(), dto.getEmail(), Role.valueOf(dto.getRole().name()))));
    }
}
