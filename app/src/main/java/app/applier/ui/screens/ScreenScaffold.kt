package app.applier.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import app.applier.ui.theme.Ap

/** One UI-style screen: big collapsing title on pure black, content in rounded cards. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: LazyListScope.() -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = Ap.Black,
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(title, color = Ap.Text)
                        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                    }
                },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = Ap.Black, scrolledContainerColor = Ap.Black, titleContentColor = Ap.Text),
                expandedHeight = 168.dp,
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 24.dp),
            content = content,
        )
    }
}
