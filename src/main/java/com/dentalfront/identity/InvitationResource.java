package com.dentalfront.identity;

import com.dentalfront.generated.api.InvitationsApi;
import com.dentalfront.generated.model.CodeSetupDto;
import com.dentalfront.generated.model.InvitationAcceptanceDto;
import com.dentalfront.generated.model.InvitationDto;
import com.dentalfront.generated.model.RoleDto;
import com.dentalfront.generated.model.UserDto;
import jakarta.inject.Inject;

/** Translates between the API data and the internal data, and holds no other logic. */
public class InvitationResource implements InvitationsApi {
    private final UserService service;

    @Inject
    public InvitationResource(UserService service) {
        this.service = service;
    }

    @Override
    public CodeSetupDto openInvitation(InvitationDto dto) {
        CodeSetup setup = service.openInvitation(dto.getLink());
        return new CodeSetupDto().email(setup.email()).setupKey(setup.setupKey());
    }

    @Override
    public UserDto acceptInvitation(InvitationAcceptanceDto dto) {
        User user = service.accept(new InvitationAcceptance(dto.getLink(), dto.getPassword(), dto.getCode()));
        return new UserDto().id(user.id()).name(user.name()).email(user.email()).role(RoleDto.valueOf(user.role().name()));
    }
}
