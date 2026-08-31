package com.example.app_review_food.auth;

import com.example.app_review_food.R;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.example.app_review_food.HueFoodActivity;
import androidx.appcompat.app.AlertDialog;

import com.example.app_review_food.HomeActivity;
import com.example.app_review_food.AdminActivity;
import com.example.app_review_food.databinding.ActivityLoginBinding;
import com.example.app_review_food.databinding.DialogForgotPasswordBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class LoginActivity extends HueFoodActivity implements AuthContract.View {
    private ActivityLoginBinding binding;
    private AuthPresenter presenter;
    private AlertDialog forgotPasswordDialog;
    private DialogForgotPasswordBinding forgotBinding;
    private Button forgotPasswordSendButton;
    private boolean forgotPasswordLoading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        presenter = new AuthPresenter(this);

        binding.btnLogin.setOnClickListener(v -> {
            forgotPasswordLoading = false;
            presenter.login(binding.etEmail.getText().toString(),
                    binding.etPassword.getText().toString());
        });
        binding.btnForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
        binding.btnNavRegister.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
        binding.btnContinueGuest.setOnClickListener(v -> {
            Intent intent = new Intent(this, HomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        presenter.checkCurrentSession();
    }

    private void showForgotPasswordDialog() {
        forgotBinding = DialogForgotPasswordBinding.inflate(getLayoutInflater());
        String currentEmail = binding.etEmail.getText().toString().trim();
        forgotBinding.etForgotEmail.setText(currentEmail);

        forgotPasswordDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.forgot_password_title)
                .setView(forgotBinding.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.forgot_password_send, null)
                .create();
        forgotPasswordDialog.setOnShowListener(dialog -> {
            forgotPasswordSendButton = forgotPasswordDialog.getButton(
                    AlertDialog.BUTTON_POSITIVE);
            forgotBinding.etForgotEmail.setOnEditorActionListener((view, actionId, event) -> {
                forgotPasswordSendButton.performClick();
                return true;
            });
            forgotPasswordSendButton.setOnClickListener(v -> {
                forgotPasswordLoading = true;
                presenter.resetPassword(forgotBinding.etForgotEmail.getText() == null
                        ? "" : forgotBinding.etForgotEmail.getText().toString());
            });
        });
        forgotPasswordDialog.setOnDismissListener(dialog -> clearForgotPasswordDialog());
        forgotPasswordDialog.show();
    }

    @Override
    public void showLoading() {
        if (forgotPasswordLoading && forgotBinding != null) {
            forgotBinding.progressForgotPassword.setVisibility(View.VISIBLE);
            if (forgotPasswordSendButton != null) forgotPasswordSendButton.setEnabled(false);
            forgotBinding.etForgotEmail.setEnabled(false);
            return;
        }
        binding.progressBarLogin.setVisibility(View.VISIBLE);
        binding.btnLogin.setText("");
        binding.btnLogin.setEnabled(false);
        binding.btnNavRegister.setEnabled(false);
        binding.btnForgotPassword.setEnabled(false);
        binding.btnContinueGuest.setEnabled(false);
    }

    @Override
    public void hideLoading() {
        binding.progressBarLogin.setVisibility(View.GONE);
        binding.btnLogin.setText(R.string.login_action);
        binding.btnLogin.setEnabled(true);
        binding.btnNavRegister.setEnabled(true);
        binding.btnForgotPassword.setEnabled(true);
        binding.btnContinueGuest.setEnabled(true);
        if (forgotBinding != null) forgotBinding.progressForgotPassword.setVisibility(View.GONE);
        if (forgotPasswordSendButton != null) forgotPasswordSendButton.setEnabled(true);
        if (forgotBinding != null) forgotBinding.etForgotEmail.setEnabled(true);
        forgotPasswordLoading = false;
    }

    @Override
    public void onLoginSuccess(String role) {
        if (isFinishing() || isDestroyed()) return;
        Class<?> destination = "admin".equals(role) ? AdminActivity.class : HomeActivity.class;
        Intent intent = new Intent(this, destination);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override public void onRegisterVerificationSent() { }

    @Override
    public void onEmailVerificationRequired() {
        if (isFinishing() || isDestroyed()) return;
        Intent intent = new Intent(this, VerifyEmailActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override public void onVerificationEmailSent() { }

    @Override
    public void onPasswordResetEmailSent() {
        if (isFinishing() || isDestroyed()) return;
        if (forgotPasswordDialog != null) forgotPasswordDialog.dismiss();
        Toast.makeText(this,
                "Đã gửi liên kết đặt lại mật khẩu. Vui lòng kiểm tra hộp thư của bạn.",
                Toast.LENGTH_LONG).show();
    }

    private void clearForgotPasswordDialog() {
        forgotPasswordDialog = null;
        forgotBinding = null;
        forgotPasswordSendButton = null;
        forgotPasswordLoading = false;
    }

    @Override
    public void onError(String message) {
        if (isFinishing() || isDestroyed()) return;
        if (forgotPasswordDialog != null && forgotBinding != null && forgotPasswordDialog.isShowing()) {
            forgotBinding.tilForgotEmail.setError(message);
            forgotBinding.etForgotEmail.requestFocus();
        } else {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (forgotPasswordDialog != null) forgotPasswordDialog.dismiss();
        if (presenter != null) presenter.detachView();
        binding = null;
        super.onDestroy();
    }
}
