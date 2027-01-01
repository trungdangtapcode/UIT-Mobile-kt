package vn.edu.uit.mobile.designsystem

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import vn.edu.uit.mobile.core.designsystem.R

@Composable fun StudyLedgerMark(modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).background(colorResource(R.color.study_ledger_icon_background), TechnicalShapes.Control),
        contentAlignment = Alignment.Center
    ) {
        Image(painterResource(R.drawable.study_ledger_mark), null, Modifier.fillMaxSize())
    }
}

@Composable fun CampusBackdrop(modifier: Modifier = Modifier) {
    val paper = MaterialTheme.colorScheme.background
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = .09f)
    Box(modifier.background(Brush.verticalGradient(listOf(tint, paper))))
}

fun courseIcon(code: String): ImageVector {
    val name = code.uppercase()
    return when {
        name.contains("IT004") || name.contains("DATABASE") || name.contains("SQL") -> Icons.Outlined.Storage
        name.contains("IT003") || name.contains("ALGORITHM") -> Icons.Outlined.AccountTree
        name.startsWith("SE") || name.contains("SOFTWARE") -> Icons.Outlined.DataObject
        name.startsWith("CS") || name.contains("MACHINE") || name.contains("AI") -> Icons.Outlined.Memory
        name.startsWith("NT") || name.contains("NETWORK") -> Icons.Outlined.Router
        name.contains("SECURITY") -> Icons.Outlined.Security
        else -> Icons.Outlined.Terminal
    }
}
