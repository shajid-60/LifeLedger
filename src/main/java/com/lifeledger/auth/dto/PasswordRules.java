package com.lifeledger.auth.dto;

/**
 * Password policy shared by registration and password change: at least one letter and one
 * digit (length 8-72 is checked separately; BCrypt ignores bytes after 72).
 */
public final class PasswordRules {

    public static final String PATTERN = "^(?=.*[A-Za-z])(?=.*\\d).+$";
    public static final String MESSAGE = "password must contain at least one letter and one digit";

    private PasswordRules() {
    }
}
