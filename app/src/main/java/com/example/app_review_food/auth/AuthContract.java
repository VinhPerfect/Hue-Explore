package com.example.app_review_food.auth;

public interface AuthContract {
    interface View {
        void showLoading();
        void hideLoading();
        void onLoginSuccess(String role);
        void onRegisterVerificationSent();
        void onEmailVerificationRequired();
        void onVerificationEmailSent();
        void onPasswordResetEmailSent();
        void onError(String message);
    }

    interface Presenter {
        void login(String email, String password);
        void register(String displayName, String email, String password);
        void resetPassword(String email);
        void resendVerificationEmail();
        void completeEmailVerification();
        void checkCurrentSession();
        void detachView();
    }
}
