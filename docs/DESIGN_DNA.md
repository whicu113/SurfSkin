# SurfSkin Design DNA

This page describes the existing SurfSkin visual language so every new screen stays consistent.

## Colour roles
- **Brand / primary:** Cobalt `BrandPrimary #2563EB` (light), `BrandPrimaryDark #60A5FA` (dark); containers `#DBEAFE` / `#1E3A8A`; on-container `#1E40AF`.
- **Surfaces:** light background `#F8FAFC`, surface `#FFFFFF`, elevated/variant `#F1F5F9`, border `#E2E8F0`; dark background `#0B0F17`, surface `#111827`, elevated/variant `#1E293B`, border `#334155`.
- **Text:** light `#0F172A` / `#475569`; dark `#F8FAFC` / `#94A3B8`.
- **Semantic:** normal `#16A34A`, cancelled `#DC2626`, substitution `#D97706`, EVA `#0284C7`, room change `#7C3AED`.
- Always use `MaterialTheme.colorScheme.*` or the semantic tokens in `ui/theme/Color.kt`. No literal colours in screens.

## Typography (`AppTypography`)
- `headlineSmall` 22sp / 28sp SemiBold (screen and detail headings).
- `titleLarge` 18sp SemiBold (top bars); `titleMedium` 16sp SemiBold (card titles); `titleSmall` 14sp Medium (row titles, buttons).
- `bodyLarge` 15sp / 22sp (long message text); `bodyMedium` 13.5sp / 19sp (previews); `bodySmall` 12sp (meta text).
- `labelLarge` 14sp SemiBold, `labelMedium` 12sp Medium, `labelSmall` 11sp Medium (section labels, pills, timestamps).

## Shape, spacing, size
- Radii (`AppRadius`): `xs 6`, `sm 8`, `md 12`, `lg 16`, `xl 24`, `full 999`. Cards use `lg`; buttons and fields `md`; chips and pills `sm` or `xs`.
- Spacing (`AppSpacing`): `xxs 4`, `xs 6`, `sm 8`, `md 12`, `lg 16`, `xl 20`, `xxl 24`.
- Sizes (`AppSizes`): button height 50dp, icon sizes 16/20/24dp, border 1dp, max content width 640dp. Touch targets stay at least 48dp.

## Elevation and borders
- Flat cards: 1dp outline border on `surface`, no heavy shadow. Bottom bars, composer bars and FABs use small tonal/elevation separation. Sheets use `surface` with rounded top corners (`xl`) and a drag handle.

## Density and copy
- Spacious lists: card padding `md`–`lg`, `sm`–`md` gaps, whitespace and weight (not colour blocks) create hierarchy.
- German, short, direct, informal where the app already uses "du" ("Entwurf gespeichert", "Erneut versuchen"). State is always written out with an icon and label, never colour alone.

## Motion
- `AppAnim.fastMs 150`, `AppAnim.mediumMs 240`. Fades, expand/collapse and `AnimatedVisibility` only; no decorative loops except skeletons. Respect the system animation scale (existing screens disable motion when animations are off). Swipes and sheets give short, direct feedback.

## States
- Loading: `AppSkeletonSchedule` or `LinearProgressIndicator`. Empty / offline / error: `AppStateCard` with icon, title, explanation and a clear action. Unavailable features are hidden or explained with `CommunicationFallbackScreen`; no dead buttons.

## Opportunities without breaking consistency
- Use `AppStatusPill`, `AppStateCard`, `AppSettingsToggleRow` and the shared `AppComponents` additions (`AppUnreadBadge`, `AppInitialAvatar`, `AppSectionHeader`, `AppBottomNav`) for Mail and Kanäle.
- Unread state may use a small primary dot and weight change instead of colour fills. Long text uses `bodyLarge`, previews `bodyMedium`. Keep one cobalt accent per screen.
