package com.dentalfront.identity;

import com.dentalfront.audit.AuditLog;
import com.dentalfront.generated.model.ErrorCodeDto;
import com.dentalfront.platform.Passwords;
import com.dentalfront.platform.PhoneCodes;
import com.dentalfront.platform.ProblemException;
import com.dentalfront.platform.RequestContext;
import com.dentalfront.platform.Secrets;
import com.dentalfront.platform.Transactions;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

public class DefaultUserService implements UserService {
    private static final Duration LINK_LIMIT = Duration.ofDays(7);
    private static final int PASSWORD_LENGTH = 12;

    private final UserRepository users;
    private final AuditLog audit;
    private final Transactions transactions;
    private final Clock clock;

    public DefaultUserService(UserRepository users, AuditLog audit, Transactions transactions, Clock clock) {
        this.users = users;
        this.audit = audit;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public String invite(RequestContext ctx, NewUser newUser) {
        users.findByEmail(newUser.email()).ifPresent(user -> {
            if (user.passwordHash() != null || !user.practiceId().equals(ctx.practiceId())) {
                throw new ProblemException(409, ErrorCodeDto.EMAIL_IN_USE, "This email already has a login");
            }
        });
        String link = Secrets.random();
        UUID userId = UUID.randomUUID();
        return transactions.inOne(() -> {
            users.insertInvited(ctx, userId, newUser, Secrets.hash(link), PhoneCodes.newKey());
            audit.record(ctx, "USER_INVITED", userId);
            return link;
        });
    }

    @Override
    public CodeSetup openInvitation(String link) {
        StoredUser user = invited(link);
        return new CodeSetup(user.email(), user.codeSecret());
    }

    @Override
    public User accept(InvitationAcceptance acceptance) {
        StoredUser user = invited(acceptance.link());
        if (acceptance.password().length() < PASSWORD_LENGTH) {
            throw new ProblemException(422, ErrorCodeDto.INVALID_SETUP, "The password needs at least 12 characters");
        }
        if (!PhoneCodes.matches(acceptance.code(), user.codeSecret(), clock.instant())) {
            throw new ProblemException(422, ErrorCodeDto.INVALID_SETUP, "The code is not right");
        }
        String passwordHash = Passwords.hash(acceptance.password());
        return transactions.inOne(() -> {
            users.activate(user.id(), passwordHash);
            audit.recordSignIn(user.practiceId(), user.email(), "USER_ACTIVATED");
            return new User(user.id(), user.name(), user.email(), user.role());
        });
    }

    private StoredUser invited(String link) {
        OffsetDateTime oldest = OffsetDateTime.now(clock).minus(LINK_LIMIT);
        return users.findInvited(Secrets.hash(link))
                .filter(user -> user.invitedAt().isAfter(oldest))
                .orElseThrow(() -> new ProblemException(410, ErrorCodeDto.INVITATION_GONE, "Please ask for a new link"));
    }
}
