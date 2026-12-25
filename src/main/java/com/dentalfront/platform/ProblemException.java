package com.dentalfront.platform;

import com.dentalfront.generated.model.ErrorCodeDto;

/** An expected refusal, sent to the web app as a status, a code and a message. */
public class ProblemException extends RuntimeException {
    private final int status;
    private final ErrorCodeDto code;

    public ProblemException(int status, ErrorCodeDto code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public ErrorCodeDto code() {
        return code;
    }
}
