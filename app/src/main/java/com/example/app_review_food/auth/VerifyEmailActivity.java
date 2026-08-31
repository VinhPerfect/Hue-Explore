package com.example.app_review_food.auth;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.example.app_review_food.HueFoodActivity;

import com.example.app_review_food.AdminActivity;
import com.example.app_review_food.HomeActivity;
import com.example.app_review_food.R;
import com.example.app_review_food.databinding.ActivityVerifyEmailBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class VerifyEmailActivity extends HueFoodActivity implements AuthContract.View {
    public static final String EXTRA_START_COOLDOWN = "start_verification_cooldown";
    private static final long RESEND_COOLDOWN_MS = 60_000L;

    private ActivityVerifyEmailBinding binding;
    private AuthPresenter presenter;
    private CountDownTimer cooldownTimer;
    private boolean cooldownActive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityVerifyEmailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        presenter = new AuthPresenter(this);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            openLoginAndClearTask();
            return;
        }
        binding.tvVerificationEmail.setText(user.getEmail() == null ? "" : user.getEmail());
        binding.btnVerificationConfirmed.setOnClickListener(v -> presenter.completeEmailVerification());
        binding.btnResendVerification.setOnClickListener(v -> {
            if (!cooldownActive) presenter.resendVerificationEmail();
        });
        binding.btnVerificationLogout.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            openLoginAndClearTask();
        });
        if (getIntent().getBooleanExtra(EXTRA_START_COOLDOWN, false)) {
            startCooldown();
        }
    }

    private void startCooldown() {
        cooldownActive = true;
        binding.btnResendVerification.setEnabled(false);
        if (cooldownTimer != null) cooldownTimer.cancel();
        cooldownTimer = new CountDownTimer(RESEND_COOLDOWN_MS, 1_000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long seconds = (millisUntilFinished + 999L) / 1_000L;
                binding.btnResendVerification.setText(
                        getString(R.string.verify_email_resend_seconds, seconds));
            }

            @Override
            public void onFinish() {
                cooldownActive = false;
                binding.btnResendVerification.setEnabled(true);
                binding.btnResendVerification.setText(R.string.verify_email_resend);
            }
        }.start();
    }

    @Override
    public void showLoading() {
        binding.progressVerification.setVisibility(View.VISIBLE);
        binding.btnVerificationConfirmed.setEnabled(false);
        binding.btnResendVerification.setEnabled(false);
    }

    @Override
    public void hideLoading() {
        binding.progressVerification.setVisibility(View.GONE);
        binding.btnVerificationConfirmed.setEnabled(true);
        binding.btnResendVerification.setEnabled(!cooldownActive);
    }

    @Override
    public void onLoginSuccess(String role) {
        Class<?> destination = "admin".equals(role) ? AdminActivity.class : HomeActivity.class;
        Intent intent = new Intent(this, destination);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override public void onRegisterVerificationSent() { }

    @Override
    public void onEmailVerificationRequired() {
        Toast.makeText(this, R.string.verify_email_not_verified, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onVerificationEmailSent() {
        Toast.makeText(this, R.string.verify_email_resent, Toast.LENGTH_LONG).show();
        startCooldown();
    }

    @Override public void onPasswordResetEmailSent() { }

    @Override
    public void onError(String message) {
        if (!isFinishing() && !isDestroyed()) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void openLoginAndClearTask() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        if (cooldownTimer != null) cooldownTimer.cancel();
        if (presenter != null) presenter.detachView();
        binding = null;
        super.onDestroy();
    }
}
