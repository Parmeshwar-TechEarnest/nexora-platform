package com.platform.auth;

public class MfaRequiredException extends RuntimeException {

	public MfaRequiredException() {
		super("Enter the authenticator code");
	}

}
