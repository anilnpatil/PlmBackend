package com.nextfirst.plm.electrical.exception;

import com.nextfirst.plm.auth.exception.AuthResourceNotFoundException;

public class ElectricalResourceNotFoundException extends AuthResourceNotFoundException {
    public ElectricalResourceNotFoundException(String resource, Object id) {
        super(resource, id);
    }
}
