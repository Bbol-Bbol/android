package com.bbolbbol.app.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset

private val KakaoYellow = Color(0xFFFEE500)
private val KakaoLabel = Color(0xD9000000)

//TODO(김세원): StartViewModel
@Composable
fun StartScreen(
    onKakaoLogin: () -> Unit,
    onSignUp: () -> Unit,
    onLogin: () -> Unit,
){
    val buttonShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ){
        Spacer(Modifier.weight(1f))
        Text("뽈뽈", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.weight(1f))

        Button(
            onClick = onKakaoLogin,
            shape = buttonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = KakaoYellow,
                contentColor = KakaoLabel,
            ),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ){
            Text("카카오로 시작하기", fontWeight = FontWeight.SemiBold)
        }

        OutlinedButton(
            onClick = onSignUp,
            shape = buttonShape,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ){
            Text(
                "이메일로 회원가입",
                fontWeight = FontWeight.SemiBold
            )
        }

        TextButton(
            onClick = onLogin,
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier
                .align(Alignment.Start)
                .offset(y = (-12).dp),
        ) {
            Text(
                "로그인하기",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(100.dp))
    }
}
