package com.example.app_review_food.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.example.app_review_food.HueFoodActivity;

import com.example.app_review_food.R;
import com.example.app_review_food.databinding.ActivityRegisterBinding;

public class RegisterActivity extends HueFoodActivity implements AuthContract.View {
    private ActivityRegisterBinding binding;
    private AuthPresenter presenter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        presenter = new AuthPresenter(this);

        binding.btnRegister.setOnClickListener(v -> register());
        binding.btnNavLogin.setOnClickListener(v -> finish());
    }

    private void register() {
        String displayName = binding.etFullName.getText().toString().trim();
        String email = binding.etRegisterEmail.getText().toString().trim();
        String password = binding.etRegisterPassword.getText().toString();
        String confirmation = binding.etConfirmPassword.getText().toString();
        if (!password.equals(confirmation)) {
            onError("Mật khẩu xác nhận không khớp.");
            return;
        }
        presenter.register(displayName, email, password);
    }

    @Override
    public void showLoading() {
        binding.progressBarRegister.setVisibility(View.VISIBLE);
        binding.btnRegister.setEnabled(false);
        binding.btnNavLogin.setEnabled(false);
    }

    @Override
    public void hideLoading() {
        binding.progressBarRegister.setVisibility(View.GONE);
        binding.btnRegister.setEnabled(true);
        binding.btnNavLogin.setEnabled(true);
    }

    @Override public void onLoginSuccess(String role) { }

    @Override
    public void onRegisterVerificationSent() {
        if (isFinishing() || isDestroyed()) return;
        Toast.makeText(this, R.string.verify_email_sent, Toast.LENGTH_LONG).show();
        openVerifyEmail(true);
    }

    @Override
    public void onEmailVerificationRequired() {
        if (!isFinishing() && !isDestroyed()) openVerifyEmail(false);
    }

    private void openVerifyEmail(boolean startCooldown) {
        Intent intent = new Intent(this, VerifyEmailActivity.class);
        intent.putExtra(VerifyEmailActivity.EXTRA_START_COOLDOWN, startCooldown);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override public void onVerificationEmailSent() { }
    @Override public void onPasswordResetEmailSent() { }

    @Override
    public void onError(String message) {
        if (!isFinishing() && !isDestroyed()) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        if (presenter != null) presenter.detachView();
        binding = null;
        super.onDestroy();
    }
}
