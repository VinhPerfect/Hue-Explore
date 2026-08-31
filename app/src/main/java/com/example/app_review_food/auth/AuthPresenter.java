package com.example.app_review_food.auth;

import android.util.Patterns;
import android.util.Log;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class AuthPresenter implements AuthContract.Presenter {
    private static final String TAG = "AuthPresenter";
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();
    private AuthContract.View view;
    private boolean processing;

    public AuthPresenter(AuthContract.View view) {
        this.view = view;
    }

    @Override
    public void checkCurrentSession() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || processing) return;
        processing = true;
        showLoading();
        reloadAndContinue(user);
    }

    @Override
    public void login(String email, String password) {
        if (processing || !validateEmail(email)) return;
        if (password == null || password.isEmpty()) {
            error("Mật khẩu không được để trống.");
            return;
        }
        processing = true;
        showLoading();
        auth.signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    FirebaseUser user = result.getUser();
                    if (user == null) finishWithError("Không thể xác định tài khoản đăng nhập.");
                    else reloadAndContinue(user);
                })
                .addOnFailureListener(exception -> finishWithError(resolveLoginError(exception)));
    }

    private void reloadAndContinue(FirebaseUser user) {
        user.reload()
                .addOnSuccessListener(unused -> {
                    FirebaseUser refreshed = auth.getCurrentUser();
                    if (refreshed == null) {
                        finishWithError("Phiên đăng nhập không còn hợp lệ.");
                    } else if (!refreshed.isEmailVerified()) {
                        processing = false;
                        hideLoading();
                        if (view != null) view.onEmailVerificationRequired();
                    } else {
                        ensureProfileThenLogin(refreshed);
                    }
                })
                .addOnFailureListener(exception -> finishWithError(resolveNetworkError(
                        exception, "Không thể kiểm tra trạng thái xác minh email.")));
    }

    private void ensureProfileThenLogin(FirebaseUser user) {
        firestore.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(document -> {
                    if (!document.exists()) {
                        createVerifiedProfile(user);
                        return;
                    }
                    String accountStatus = document.getString("accountStatus");
                    if ("disabled".equals(accountStatus)) {
                        auth.signOut();
                        finishWithError("Tài khoản của bạn đã bị vô hiệu hóa.");
                        return;
                    }
                    String role = document.getString("role");
                    finishWithLogin("admin".equals(role) ? "admin" : "user");
                })
                .addOnFailureListener(exception -> finishWithError(resolveNetworkError(
                        exception, "Không thể kiểm tra hồ sơ người dùng lúc này.")));
    }

    private void createVerifiedProfile(FirebaseUser user) {
        String email = user.getEmail() == null ? "" : user.getEmail();
        String displayName = user.getDisplayName();
        if (displayName == null || displayName.trim().isEmpty()) {
            int separator = email.indexOf('@');
            displayName = separator > 0 ? email.substring(0, separator) : "Người dùng";
        }

        Map<String, Object> profile = new HashMap<>();
        profile.put("displayName", displayName.trim());
        profile.put("email", email);
        profile.put("avatarUrl", "");
        profile.put("role", "user");
        profile.put("reviewCount", 0L);
        profile.put("emailVerified", true);
        profile.put("accountStatus", "active");
        profile.put("createdAt", FieldValue.serverTimestamp());
        profile.put("updatedAt", FieldValue.serverTimestamp());

        firestore.collection("users").document(user.getUid()).set(profile)
                .addOnSuccessListener(unused -> finishWithLogin("user"))
                .addOnFailureListener(exception -> finishWithError(resolveNetworkError(
                        exception, "Email đã xác minh nhưng chưa thể tạo hồ sơ. Vui lòng thử lại.")));
    }

    @Override
    public void register(String displayName, String email, String password) {
        String name = displayName == null ? "" : displayName.trim();
        if (processing) return;
        if (name.isEmpty()) {
            error("Họ tên không được để trống.");
            return;
        }
        if (!validateEmail(email) || !validateStrongPassword(password)) return;

        processing = true;
        showLoading();
        auth.createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    FirebaseUser user = result.getUser();
                    if (user == null) {
                        finishWithError("Không thể tạo tài khoản lúc này.");
                        return;
                    }
                    UserProfileChangeRequest profile = new UserProfileChangeRequest.Builder()
                            .setDisplayName(name)
                            .build();
                    user.updateProfile(profile)
                            .continueWithTask(task -> {
                                if (!task.isSuccessful() && task.getException() != null) {
                                    throw task.getException();
                                }
                                return user.sendEmailVerification();
                            })
                            .addOnSuccessListener(unused -> {
                                processing = false;
                                hideLoading();
                                if (view != null) view.onRegisterVerificationSent();
                            })
                            .addOnFailureListener(exception -> {
                                processing = false;
                                hideLoading();
                                error("Tài khoản đã được tạo nhưng chưa gửi được email xác minh. Hãy gửi lại email.");
                                if (view != null) view.onEmailVerificationRequired();
                            });
                })
                .addOnFailureListener(exception -> finishWithError(resolveRegisterError(exception)));
    }

    @Override
    public void resendVerificationEmail() {
        FirebaseUser user = auth.getCurrentUser();
        if (processing || user == null) {
            if (user == null) error("Phiên đăng ký không còn hợp lệ. Vui lòng đăng nhập lại.");
            return;
        }
        if (user.isEmailVerified()) {
            completeEmailVerification();
            return;
        }
        processing = true;
        showLoading();
        user.sendEmailVerification()
                .addOnSuccessListener(unused -> {
                    processing = false;
                    hideLoading();
                    if (view != null) view.onVerificationEmailSent();
                })
                .addOnFailureListener(exception -> finishWithError(resolveVerificationError(exception)));
    }

    @Override
    public void completeEmailVerification() {
        FirebaseUser user = auth.getCurrentUser();
        if (processing || user == null) {
            if (user == null) error("Phiên đăng ký không còn hợp lệ. Vui lòng đăng nhập lại.");
            return;
        }
        processing = true;
        showLoading();
        reloadAndContinue(user);
    }

    @Override
    public void resetPassword(String email) {
        if (processing || !validateEmail(email)) return;
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        processing = true;
        showLoading();
        firestore.collection("users")
                .whereEqualTo("email", normalizedEmail)
                .limit(1)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot.isEmpty()) {
                        finishWithError("Email này chưa được đăng ký.");
                        return;
                    }
                    sendPasswordResetEmail(normalizedEmail);
                })
                .addOnFailureListener(exception -> finishWithError(resolveNetworkError(
                        exception,
                        "Không thể kiểm tra email lúc này. Vui lòng thử lại.")));
    }

    private void sendPasswordResetEmail(String email) {
        auth.sendPasswordResetEmail(email)
                .addOnSuccessListener(unused -> {
                    processing = false;
                    hideLoading();
                    if (view != null) view.onPasswordResetEmailSent();
                })
                .addOnFailureListener(exception -> {
                    if (exception instanceof FirebaseAuthInvalidUserException) {
                        FirebaseAuthInvalidUserException invalidUser =
                                (FirebaseAuthInvalidUserException) exception;
                        if ("ERROR_USER_DISABLED".equals(invalidUser.getErrorCode())) {
                            finishWithError("Tài khoản này đã bị vô hiệu hóa. Vui lòng liên hệ hỗ trợ.");
                            return;
                        }
                        Log.e(TAG,
                                "Firestore có email nhưng Firebase Authentication không có user tương ứng: "
                                        + email);
                        finishWithError("Dữ liệu tài khoản chưa đồng bộ. Vui lòng liên hệ hỗ trợ.");
                        return;
                    }
                    finishWithError(resolveResetError(exception));
                });
    }

    private boolean validateEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            error("Email không được để trống.");
            return false;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            error("Định dạng email không hợp lệ.");
            return false;
        }
        return true;
    }

    private boolean validateStrongPassword(String password) {
        if (password == null || password.isEmpty()) {
            error("Mật khẩu không được để trống.");
            return false;
        }
        if (password.length() < 8 || !password.matches(".*[A-Za-z].*") || !password.matches(".*[0-9].*")) {
            error("Mật khẩu phải có ít nhất 8 ký tự, gồm chữ và số.");
            return false;
        }
        return true;
    }

    private void finishWithLogin(String role) {
        processing = false;
        hideLoading();
        if (view != null) view.onLoginSuccess(role);
    }

    private void finishWithError(String message) {
        processing = false;
        hideLoading();
        error(message);
    }

    private void showLoading() { if (view != null) view.showLoading(); }
    private void hideLoading() { if (view != null) view.hideLoading(); }
    private void error(String message) { if (view != null) view.onError(message); }

    private String resolveNetworkError(Exception exception, String fallback) {
        return exception instanceof FirebaseNetworkException
                ? "Không có kết nối mạng. Vui lòng thử lại." : fallback;
    }

    private String resolveLoginError(Exception exception) {
        if (exception instanceof FirebaseNetworkException) return "Không có kết nối mạng. Vui lòng thử lại.";
        if (exception instanceof FirebaseAuthInvalidUserException) return "Tài khoản không tồn tại hoặc đã bị vô hiệu hóa.";
        if (exception instanceof FirebaseAuthInvalidCredentialsException) return "Email hoặc mật khẩu không chính xác.";
        return "Đăng nhập không thành công. Vui lòng thử lại.";
    }

    private String resolveRegisterError(Exception exception) {
        if (exception instanceof FirebaseNetworkException) return "Không có kết nối mạng. Vui lòng thử lại.";
        if (exception instanceof FirebaseAuthUserCollisionException) {
            return "Email này đã được đăng ký. Vui lòng đăng nhập hoặc sử dụng email khác.";
        }
        if (exception instanceof FirebaseAuthWeakPasswordException) {
            return "Mật khẩu chưa đủ mạnh. Vui lòng dùng ít nhất 8 ký tự, gồm chữ và số.";
        }
        if (exception instanceof FirebaseAuthInvalidCredentialsException) return "Định dạng email không hợp lệ.";
        return "Đăng ký không thành công. Vui lòng thử lại.";
    }

    private String resolveVerificationError(Exception exception) {
        if (exception instanceof FirebaseNetworkException) return "Không có kết nối mạng. Vui lòng thử lại.";
        if (exception instanceof FirebaseTooManyRequestsException) return "Bạn đã gửi quá nhiều yêu cầu. Vui lòng chờ rồi thử lại.";
        return "Không thể gửi email xác minh lúc này.";
    }

    private String resolveResetError(Exception exception) {
        if (exception instanceof FirebaseNetworkException) return "Không có kết nối mạng. Vui lòng thử lại.";
        if (exception instanceof FirebaseTooManyRequestsException) return "Bạn đã gửi quá nhiều yêu cầu. Vui lòng chờ rồi thử lại.";
        return "Không thể gửi yêu cầu đặt lại mật khẩu lúc này. Vui lòng thử lại.";
    }

    @Override
    public void detachView() { view = null; }
}
