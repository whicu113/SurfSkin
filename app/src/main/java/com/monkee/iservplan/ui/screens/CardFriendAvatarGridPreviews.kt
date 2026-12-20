package com.monkee.iservplan.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.monkee.iservplan.data.FriendOverlap
import com.monkee.iservplan.data.SubjectColorManager
import com.monkee.iservplan.model.UserProfile
import com.monkee.iservplan.ui.theme.FriendColorPalette
import com.monkee.iservplan.ui.theme.SubjectLime
import com.monkee.iservplan.ui.theme.TagesbandBgDark

private fun previewBadges(count: Int): List<FriendOverlap.CardFriendBadge> {
    val names = listOf(
        "Charlotte", "Lukas", "Maximilian-Alexander", "Anna-Sophie",
        "Kilian", "Katharina-Elisabeth", "Jonas", "Emily",
        "Sebastian", "Viktoria", "Tim", "Franziska"
    )
    return (0 until count).map { idx ->
        val name = names[idx % names.size]
        FriendOverlap.CardFriendBadge(
            friend = UserProfile(id = "p_$idx", name = name, isOwn = false, courses = emptyList()),
            colorIndex = idx % FriendColorPalette.size,
            initials = FriendOverlap.formatTwoLetterInitials(name)
        )
    }
}

@Composable
private fun PreviewCardFriendsWrap(count: Int) {
    Box(
        modifier = Modifier
            .width(360.dp)
            .background(TagesbandBgDark)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .width(180.dp)
                .background(SubjectLime)
                .padding(12.dp)
        ) {
            CardFriendAvatarGrid(
                friends = previewBadges(count),
                cardFillColor = SubjectLime,
                textColor = SubjectColorManager.contrastTextColor(SubjectLime)
            )
        }
    }
}

@Preview(name = "Card Friends 0", widthDp = 360) @Composable private fun P0() = PreviewCardFriendsWrap(0)
@Preview(name = "Card Friends 1", widthDp = 360) @Composable private fun P1() = PreviewCardFriendsWrap(1)
@Preview(name = "Card Friends 3", widthDp = 360) @Composable private fun P3() = PreviewCardFriendsWrap(3)
@Preview(name = "Card Friends 5", widthDp = 360) @Composable private fun P5() = PreviewCardFriendsWrap(5)
@Preview(name = "Card Friends 8", widthDp = 360) @Composable private fun P8() = PreviewCardFriendsWrap(8)
@Preview(name = "Card Friends 12 (1.3x)", widthDp = 360, fontScale = 1.3f) @Composable private fun P12() = PreviewCardFriendsWrap(12)
