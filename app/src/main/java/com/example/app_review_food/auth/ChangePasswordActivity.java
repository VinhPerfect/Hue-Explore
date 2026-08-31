package com.example.app_review_food.auth;

import android.os.Bundle;
import android.util.Log;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import com.example.app_review_food.HueFoodActivity;

import com.example.app_review_food.R;
import com.example.app_review_food.databinding.ActivityChangePasswordBinding;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;

public class ChangePasswordActivity extends HueFoodActivity {
    private static final String TAG = "ChangePassword";
    private ActivityChangePasswordBinding binding;
    private FirebaseUser user;
    private boolean submitting;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityChangePasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbarChangePassword.setNavigationOnClickListener(v -> finish());
        binding.btnChangePassword.setOnClickListener(v -> updatePassword());

        user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getEmail() == null) {
            showAndFinish(R.string.session_invalid);
            return;
        }
        boolean usesPassword = false;
        for (UserInfo info : user.getProviderData()) {
            if (EmailAuthProvider.PROVIDER_ID.equals(info.getProviderId())) {
                usesPassword = true;
                break;
            }
        }
        if (!usesPassword) showAndFinish(R.string.profile_password_provider_unsupported);
    }

    private void updatePassword() {
        if (submitting || user == null || user.getEmail() == null) return;
        clearErrors();
        String currentPassword = text(binding.etCurrentPassword);
        String newPassword = text(binding.etNewPassword);
        String confirmation = text(binding.etConfirmNewPassword);

        if (currentPassword.isEmpty()) {
            binding.tilCurrentPassword.setError(getString(R.string.change_password_current_required));
            binding.etCurrentPassword.requestFocus();
            return;
        }
        if (newPassword.isEmpty()) {
            binding.tilNewPassword.setError(getString(R.string.change_password_new_required));
            binding.etNewPassword.requestFocus();
            return;
        }
        if (!isStrongPassword(newPassword)) {
            binding.tilNewPassword.setError(getString(R.string.change_password_weak));
            binding.etNewPassword.requestFocus();
            return;
        }
        if (confirmation.isEmpty()) {
            binding.tilConfirmNewPassword.setError(getString(R.string.change_password_confirm_required));
            binding.etConfirmNewPassword.requestFocus();
            return;
        }
        if (!newPassword.equals(confirmation)) {
            binding.tilConfirmNewPassword.setError(getString(R.string.change_password_mismatch));
            binding.etConfirmNewPassword.requestFocus();
            return;
        }
        if (newPassword.equals(currentPassword)) {
            binding.tilNewPassword.setError(getString(R.string.change_password_same));
            binding.etNewPassword.requestFocus();
            return;
        }

        setLoading(true);
        user.reauthenticate(EmailAuthProvider.getCredential(user.getEmail(), currentPassword))
                .continueWithTask(task -> {
                    if (!task.isSuccessful() && task.getException() != null) throw task.getException();
                    return user.updatePassword(newPassword);
                })
                .addOnSuccessListener(unused -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false);
                    binding.etCurrentPassword.setText("");
                    binding.etNewPassword.setText("");
                    binding.etConfirmNewPassword.setText("");
                    Snackbar.make(binding.getRoot(), R.string.change_password_success, Snackbar.LENGTH_SHORT)
                            .addCallback(new Snackbar.Callback() {
                                @Override public void onDismissed(Snackbar transientBottomBar, int event) { finish(); }
                            }).show();
                })
                .addOnFailureListener(error -> {
                    if (isFinishing() || isDestroyed()) return;
                    Log.e(TAG, "Không thể đổi mật khẩu", error);
                    setLoading(false);
                    if (error instanceof FirebaseAuthInvalidCredentialsException) {
                        binding.tilCurrentPassword.setError(getString(R.string.change_password_current_invalid));
                        binding.etCurrentPassword.requestFocus();
                    } else {
                        Snackbar.make(binding.getRoot(), resolveError(error), Snackbar.LENGTH_LONG).show();
                    }
                });
    }

    private void clearErrors() {
        binding.tilCurrentPassword.setError(null);
        binding.tilNewPassword.setError(null);
        binding.tilConfirmNewPassword.setError(null);
    }

    private void setLoading(boolean loading) {
        submitting = loading;
        binding.progressChangePassword.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnChangePassword.setEnabled(!loading);
        binding.etCurrentPassword.setEnabled(!loading);
        binding.etNewPassword.setEnabled(!loading);
        binding.etConfirmNewPassword.setEnabled(!loading);
    }

    private void showAndFinish(int message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG)
                .addCallback(new Snackbar.Callback() {
                    @Override public void onDismissed(Snackbar transientBottomBar, int event) { finish(); }
                }).show();
    }

    private String resolveError(Exception error) {
        if (error instanceof FirebaseNetworkException) return getString(R.string.auth_network_error);
        if (error instanceof FirebaseTooManyRequestsException) return getString(R.string.auth_too_many_requests);
        if (error instanceof FirebaseAuthWeakPasswordException) return getString(R.string.change_password_weak);
        return getString(R.string.change_password_error);
    }

    private static String text(android.widget.EditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    private static boolean isStrongPassword(String value) {
        return value.length() >= 8 && value.matches(".*[A-Za-z].*") && value.matches(".*[0-9].*");
    }
}
