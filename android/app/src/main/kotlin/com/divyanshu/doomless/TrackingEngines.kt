package com.divyanshu.doomless

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

data class ScrollEventSnapshot(
    val className: String,
    val fromIndex: Int,
    val toIndex: Int,
    val itemCount: Int,
    val scrollY: Int,
    val maxScrollY: Int,
    val scrollDeltaY: Int
) {
    companion object {
        fun from(event: AccessibilityEvent): ScrollEventSnapshot {
            val deltaY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                event.scrollDeltaY
            } else {
                0
            }
            return ScrollEventSnapshot(
                className = event.className?.toString() ?: "",
                fromIndex = event.fromIndex,
                toIndex = event.toIndex,
                itemCount = event.itemCount,
                scrollY = event.scrollY,
                maxScrollY = event.maxScrollY,
                scrollDeltaY = deltaY
            )
        }
    }
}

enum class SwipeOutcome {
    IGNORED,
    BASELINE_SET,
    PENDING_SETTLE,
    COUNTED
}

enum class ScrollDirection {
    UNKNOWN,
    FORWARD,
    BACKWARD
}

interface PlatformTracker {
    val packageName: String
    var lastIndex: Int

    fun isTargetPlatform(activePackage: String): Boolean {
        return activePackage == packageName
    }

    fun reset() {
        lastIndex = -1
    }
}

// Instagram Reels Logic
class InstagramTracker : PlatformTracker {
    override val packageName = "com.instagram.android"
    override var lastIndex = -1

    fun hasReelsNodes(rootNode: AccessibilityNodeInfo): Boolean {
        val nodes = rootNode.findAccessibilityNodeInfosByViewId("com.instagram.android:id/clips_video_container")
        val hasAny = nodes.any { it.isVisibleToUser }
        nodes.forEach { it.safeRecycle() }
        return hasAny
    }

    fun hasAnyReelsHierarchy(rootNode: AccessibilityNodeInfo): Boolean {
        val nodes = rootNode.findAccessibilityNodeInfosByViewId("com.instagram.android:id/clips_video_container")
        val exists = nodes.isNotEmpty()
        nodes.forEach { it.safeRecycle() }
        return exists
    }

    fun checkForNewSwipe(rootNode: AccessibilityNodeInfo, event: ScrollEventSnapshot): Boolean {
        if (!event.className.contains("RecyclerView") && !event.className.contains("ViewPager")) {
            return false
        }

        val reelsNodes = rootNode.findAccessibilityNodeInfosByViewId("com.instagram.android:id/clips_video_container")
        val isReels = reelsNodes.isNotEmpty()
        reelsNodes.forEach { it.safeRecycle() }
        if (!isReels) return false

        val currentIndex = event.fromIndex
        if (currentIndex == -1) return false

        if (lastIndex == -1) {
            lastIndex = currentIndex
            return false
        }

        // Only advance lastIndex on forward swipes so reverse scrolling (n -> n-1 -> n)
        // never re-counts already viewed Reels.
        if (currentIndex > lastIndex) {
            lastIndex = currentIndex
            return true
        }
        return false
    }
}

// YouTube Shorts Logic
class YouTubeTracker : PlatformTracker {
    override val packageName = "com.google.android.youtube"
    override var lastIndex = -1

    private var maxIndex = -1
    private var hasBaseline = false
    private var lastVideoSignature = ""
    private var lastCountTime = 0L
    private var pendingDirection = ScrollDirection.UNKNOWN
    private var pendingTargetIndex = -1
    private val seenVideoSignatures = LinkedHashSet<String>()

    companion object {
        private const val MIN_SETTLE_COVERAGE = 0.93f
        private const val FORCE_SETTLE_COVERAGE = 0.98f
        private const val INDEX_MATCHED_COVERAGE = 0.80f
        private const val MIN_SWIPE_INTERVAL_MS = 350L
        private const val MAX_SEEN_SIGNATURES = 300

        private val SHORTS_CONTAINER_IDS = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_viewer_pager"
        )

        private val SHORTS_PAGE_IDS = listOf(
            "com.google.android.youtube:id/reel_viewer_page",
            "com.google.android.youtube:id/reel_player_page_container"
        )

        private val SHORTS_LAYOUT_IDS = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_viewer_page",
            "com.google.android.youtube:id/shorts_player_view"
        )

        private val OVERLAY_PANEL_IDS = listOf(
            "com.google.android.youtube:id/engagement_panel_root",
            "com.google.android.youtube:id/engagement_panel_wrapper",
            "com.google.android.youtube:id/engagement_panel_content",
            "com.google.android.youtube:id/bottom_sheet",
            "com.google.android.youtube:id/design_bottom_sheet",
            "com.google.android.youtube:id/bottom_sheet_container",
            "com.google.android.youtube:id/panel_header",
            "com.google.android.youtube:id/modern_panel_header",
            "com.google.android.youtube:id/comment_composer",
            "com.google.android.youtube:id/comments_input_box",
            "com.google.android.youtube:id/comment_box",
            "com.google.android.youtube:id/comment_section_header"
        )

        private val BOILERPLATE_LABELS = setOf(
            "subscribe",
            "subscribed",
            "like",
            "dislike",
            "share",
            "remix",
            "shorts",
            "home",
            "subscriptions",
            "you",
            "more",
            "comments"
        )
    }

    override fun reset() {
        super.reset()
        maxIndex = -1
        hasBaseline = false
        lastVideoSignature = ""
        lastCountTime = 0L
        pendingDirection = ScrollDirection.UNKNOWN
        pendingTargetIndex = -1
        seenVideoSignatures.clear()
    }

    fun hasBaseline(): Boolean = hasBaseline

    fun isInShortsLayout(rootNode: AccessibilityNodeInfo): Boolean {
        for (id in SHORTS_LAYOUT_IDS) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            val visible = nodes.any { it.isVisibleToUser }
            nodes.forEach { it.safeRecycle() }
            if (visible) return true
        }
        return false
    }

    fun hasAnyShortsHierarchy(rootNode: AccessibilityNodeInfo): Boolean {
        for (id in SHORTS_LAYOUT_IDS) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            val exists = nodes.isNotEmpty()
            nodes.forEach { it.safeRecycle() }
            if (exists) return true
        }
        return false
    }

    /**
     * Captures the first Short as baseline when Shorts opens, before the user scrolls.
     * Prevents missing the first swipe or falsely counting entering Shorts.
     */
    fun captureBaselineIfReady(rootNode: AccessibilityNodeInfo) {
        if (hasBaseline) return
        if (isCommentOrSheetOpen(rootNode)) return

        val evaluation = inspectSettledShort(rootNode, event = null)
        if (evaluation.isSettled && evaluation.videoSignature.isNotEmpty()) {
            hasBaseline = true
            lastVideoSignature = evaluation.videoSignature
            rememberSignature(evaluation.videoSignature)
        }
    }

    fun evaluateSwipe(
        rootNode: AccessibilityNodeInfo,
        event: ScrollEventSnapshot,
        sourceNode: AccessibilityNodeInfo?
    ): SwipeOutcome {
        // 1. Only accept vertical RecyclerView / ViewPager scrolls
        val isPagerClass = event.className.contains("RecyclerView") ||
            event.className.contains("ViewPager") ||
            event.className.contains("Pager")
        if (!isPagerClass) return SwipeOutcome.IGNORED

        // 2. Ignore immediately if comment panel / bottom sheet / description sheet is open
        if (isCommentOrSheetOpen(rootNode)) return SwipeOutcome.IGNORED

        // 3. Verify that the scrolled view itself is the Shorts pager (never a comments RecyclerView)
        val rootRect = Rect()
        rootNode.getBoundsInScreen(rootRect)

        var sourceVerified = false
        if (sourceNode != null) {
            if (!isShortsPagerSource(sourceNode, rootRect)) {
                return SwipeOutcome.IGNORED
            }
            sourceVerified = true
        }

        // 4. Inspect whether a Short is completely scrolled (settled) into the viewport
        val inspection = inspectSettledShort(rootNode, event)
        if (!inspection.isInShorts) return SwipeOutcome.IGNORED

        val direction = inferDirection(event)
        updatePendingScrollHints(event, direction)

        if (!inspection.isSettled) {
            // User is mid-drag or snap animation hasn't finished yet.
            // Caller will re-check once scrolling settles.
            return SwipeOutcome.PENDING_SETTLE
        }

        val outcome = commitIfChanged(
            settledIndex = inspection.settledIndex,
            videoSignature = inspection.videoSignature,
            direction = direction,
            sourceVerified = sourceVerified
        )
        pendingDirection = ScrollDirection.UNKNOWN
        pendingTargetIndex = -1
        return outcome
    }

    fun evaluateSettle(rootNode: AccessibilityNodeInfo): SwipeOutcome {
        if (isCommentOrSheetOpen(rootNode)) {
            pendingDirection = ScrollDirection.UNKNOWN
            pendingTargetIndex = -1
            return SwipeOutcome.IGNORED
        }

        val inspection = inspectSettledShort(rootNode, event = null)
        if (!inspection.isInShorts || !inspection.isSettled) {
            return SwipeOutcome.IGNORED
        }

        val effectiveIndex = if (inspection.videoSignature != lastVideoSignature) {
            pendingTargetIndex
        } else {
            lastIndex
        }
        val outcome = commitIfChanged(
            settledIndex = effectiveIndex,
            videoSignature = inspection.videoSignature,
            direction = pendingDirection,
            sourceVerified = true
        )
        pendingDirection = ScrollDirection.UNKNOWN
        pendingTargetIndex = -1
        return outcome
    }

    private fun inferDirection(event: ScrollEventSnapshot): ScrollDirection {
        if (event.scrollDeltaY > 0) return ScrollDirection.FORWARD
        if (event.scrollDeltaY < 0) return ScrollDirection.BACKWARD

        if (lastIndex >= 0 && event.fromIndex >= 0) {
            if (event.fromIndex < lastIndex && (event.toIndex < 0 || event.toIndex <= lastIndex)) {
                return ScrollDirection.BACKWARD
            }
            if (event.toIndex > lastIndex && event.fromIndex >= lastIndex) {
                return ScrollDirection.FORWARD
            }
            if (event.fromIndex == event.toIndex && event.fromIndex < lastIndex) {
                return ScrollDirection.BACKWARD
            }
            if (event.fromIndex == event.toIndex && event.fromIndex > lastIndex) {
                return ScrollDirection.FORWARD
            }
        }
        return ScrollDirection.UNKNOWN
    }

    private fun updatePendingScrollHints(
        event: ScrollEventSnapshot,
        direction: ScrollDirection
    ) {
        if (direction != ScrollDirection.UNKNOWN) {
            pendingDirection = direction
        }
        if (event.fromIndex >= 0 && event.toIndex >= 0) {
            pendingTargetIndex = when {
                event.fromIndex == event.toIndex -> event.fromIndex
                direction == ScrollDirection.BACKWARD -> event.fromIndex
                direction == ScrollDirection.FORWARD -> event.toIndex
                lastIndex >= 0 && event.fromIndex < lastIndex -> event.fromIndex
                lastIndex >= 0 && event.toIndex > lastIndex -> event.toIndex
                else -> -1
            }
        }
        // Preserve the highest index we started from so reversing from n -> n-1
        // before maxIndex was set still remembers n.
        if (lastIndex > maxIndex) {
            maxIndex = lastIndex
        }
        if (event.toIndex > maxIndex && direction == ScrollDirection.BACKWARD && lastIndex < 0) {
            maxIndex = event.toIndex
        }
    }

    private fun commitIfChanged(
        settledIndex: Int,
        videoSignature: String,
        direction: ScrollDirection,
        sourceVerified: Boolean
    ): SwipeOutcome {
        val now = System.currentTimeMillis()

        if (!hasBaseline) {
            hasBaseline = true
            if (settledIndex >= 0) {
                lastIndex = settledIndex
                maxIndex = maxOf(maxIndex, settledIndex)
            }
            if (videoSignature.isNotEmpty()) {
                lastVideoSignature = videoSignature
                rememberSignature(videoSignature)
            }
            return SwipeOutcome.BASELINE_SET
        }

        val isSameVideo = (settledIndex >= 0 && settledIndex == lastIndex) ||
            (videoSignature.isNotEmpty() && videoSignature == lastVideoSignature)
        if (isSameVideo) {
            if (settledIndex >= 0) lastIndex = settledIndex
            return SwipeOutcome.IGNORED
        }

        // Never increment on reverse scroll (n -> n-1 -> n-2), and record the visited
        // position/signature so returning forward back to n also won't re-count.
        val isBackward = direction == ScrollDirection.BACKWARD ||
            (settledIndex >= 0 && lastIndex >= 0 && settledIndex < lastIndex && !(lastIndex >= 2 && settledIndex == 0 && direction == ScrollDirection.FORWARD))
        if (isBackward) {
            if (settledIndex >= 0) {
                maxIndex = maxOf(maxIndex, lastIndex)
                lastIndex = settledIndex
            }
            if (videoSignature.isNotEmpty()) {
                lastVideoSignature = videoSignature
                rememberSignature(videoSignature)
            }
            return SwipeOutcome.IGNORED
        }

        // Reject revisiting any Short whose index <= maxIndex (unless circular 0..2 wrap to an unseen video)
        val isCircularForwardWrap = settledIndex == 0 &&
            lastIndex >= 2 &&
            direction == ScrollDirection.FORWARD &&
            videoSignature.isNotEmpty() &&
            !seenVideoSignatures.contains(videoSignature)

        if (settledIndex >= 0 && maxIndex >= 0 && settledIndex <= maxIndex && !isCircularForwardWrap) {
            lastIndex = settledIndex
            if (videoSignature.isNotEmpty()) {
                lastVideoSignature = videoSignature
                rememberSignature(videoSignature)
            }
            return SwipeOutcome.IGNORED
        }

        // Reject any Short already seen earlier in this session
        if (videoSignature.isNotEmpty() && seenVideoSignatures.contains(videoSignature)) {
            if (settledIndex >= 0) lastIndex = settledIndex
            lastVideoSignature = videoSignature
            return SwipeOutcome.IGNORED
        }

        val hasVerifiedChange = if (sourceVerified && settledIndex >= 0 && (maxIndex >= 0 || lastIndex >= 0)) {
            settledIndex > maxOf(maxIndex, lastIndex) || isCircularForwardWrap
        } else {
            videoSignature.isNotEmpty() &&
                lastVideoSignature.isNotEmpty() &&
                videoSignature != lastVideoSignature
        }

        if (!hasVerifiedChange) {
            if (settledIndex >= 0) lastIndex = settledIndex
            if (videoSignature.isNotEmpty()) lastVideoSignature = videoSignature
            return SwipeOutcome.IGNORED
        }

        if (now - lastCountTime <= MIN_SWIPE_INTERVAL_MS) {
            return SwipeOutcome.IGNORED
        }

        lastCountTime = now
        if (settledIndex >= 0) {
            lastIndex = settledIndex
            maxIndex = maxOf(maxIndex, settledIndex)
        }
        if (videoSignature.isNotEmpty()) {
            lastVideoSignature = videoSignature
            rememberSignature(videoSignature)
        }
        return SwipeOutcome.COUNTED
    }

    private fun rememberSignature(sig: String) {
        if (sig.isEmpty()) return
        seenVideoSignatures.remove(sig)
        seenVideoSignatures.add(sig)
        while (seenVideoSignatures.size > MAX_SEEN_SIGNATURES) {
            val oldest = seenVideoSignatures.iterator().next()
            seenVideoSignatures.remove(oldest)
        }
    }

    private fun isShortsPagerSource(
        sourceNode: AccessibilityNodeInfo,
        rootRect: Rect
    ): Boolean {
        val viewId = sourceNode.viewIdResourceName
        if (viewId != null) {
            if (SHORTS_CONTAINER_IDS.contains(viewId) ||
                viewId.contains("reel_recycler") ||
                viewId.contains("reel_viewer") ||
                viewId.contains("shorts_recycler") ||
                viewId.contains("shorts_pager")
            ) {
                return true
            }
            // Any other explicit viewId (e.g., comments RecyclerView, chips list, results) is not Shorts pager.
            return false
        }

        // Fallback when source viewId is null (e.g., ViewPager2 internal RecyclerView):
        // Reject if an ancestor belongs to a comment/sheet/results container.
        var ancestor: AccessibilityNodeInfo? = sourceNode.parent
        var depth = 0
        while (ancestor != null && depth < 4) {
            val ancestorId = ancestor.viewIdResourceName ?: ""
            if (ancestorId.contains("engagement_panel") ||
                ancestorId.contains("bottom_sheet") ||
                ancestorId.contains("comment") ||
                ancestorId.contains("results")
            ) {
                ancestor.safeRecycle()
                return false
            }
            if (ancestorId.contains("reel_recycler") || ancestorId.contains("reel_viewer")) {
                ancestor.safeRecycle()
                return true
            }
            val next = ancestor.parent
            ancestor.safeRecycle()
            ancestor = next
            depth++
        }

        // Reject small or horizontal containers (comment lists, chip strips, etc.).
        val sourceRect = Rect()
        sourceNode.getBoundsInScreen(sourceRect)
        if (rootRect.height() > 0 && sourceRect.height() < (rootRect.height() * 0.55f).toInt()) {
            return false
        }
        if (rootRect.width() > 0 && sourceRect.width() < (rootRect.width() * 0.70f).toInt()) {
            return false
        }

        // Must directly host a Shorts page/player inside its subtree (comments RecyclerView never does).
        for (id in SHORTS_LAYOUT_IDS) {
            val children = sourceNode.findAccessibilityNodeInfosByViewId(id)
            val hasVisiblePlayer = children.any { it.isVisibleToUser }
            children.forEach { it.safeRecycle() }
            if (hasVisiblePlayer) return true
        }
        return false
    }

    private fun isCommentOrSheetOpen(rootNode: AccessibilityNodeInfo): Boolean {
        val rootRect = Rect()
        rootNode.getBoundsInScreen(rootRect)

        for (panelId in OVERLAY_PANEL_IDS) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(panelId)
            val visible = nodes.any { node ->
                if (!node.isVisibleToUser) return@any false
                val rect = Rect()
                node.getBoundsInScreen(rect)
                rect.width() > 80 && rect.height() > 80 &&
                    (rootRect.height() <= 0 || rect.top < rootRect.bottom)
            }
            nodes.forEach { it.safeRecycle() }
            if (visible) return true
        }

        // Detect comment composer prompt visible in YouTube comment sheets across versions
        val addCommentNodes = rootNode.findAccessibilityNodeInfosByText("Add a comment")
        val hasCommentBox = addCommentNodes.any { node ->
            if (!node.isVisibleToUser) return@any false
            val text = node.text?.toString() ?: ""
            val cls = node.className?.toString() ?: ""
            node.isEditable || cls.contains("EditText") || text.startsWith("Add a comment", ignoreCase = true)
        }
        addCommentNodes.forEach { it.safeRecycle() }
        if (hasCommentBox) return true

        return false
    }

    private data class ShortInspection(
        val isInShorts: Boolean,
        val isSettled: Boolean,
        val settledIndex: Int,
        val videoSignature: String
    )

    private fun inspectSettledShort(
        rootNode: AccessibilityNodeInfo,
        event: ScrollEventSnapshot?
    ): ShortInspection {
        val container = findVisibleNodeByIds(rootNode, SHORTS_CONTAINER_IDS)
        if (container == null) {
            // Check if Shorts player exists even without reel_recycler ID
            val fallbackPage = findVisibleNodeByIds(rootNode, SHORTS_PAGE_IDS)
                ?: findVisibleNodeByIds(rootNode, listOf("com.google.android.youtube:id/shorts_player_view"))
            if (fallbackPage == null) {
                return ShortInspection(isInShorts = false, isSettled = false, settledIndex = -1, videoSignature = "")
            }

            val indicesSettled = event != null && event.fromIndex >= 0 && event.toIndex >= 0 && event.fromIndex == event.toIndex
            val sig = extractVideoSignature(fallbackPage)
            fallbackPage.safeRecycle()
            return ShortInspection(
                isInShorts = true,
                isSettled = indicesSettled || event == null,
                settledIndex = if (indicesSettled && event != null) event.fromIndex else -1,
                videoSignature = sig
            )
        }

        val containerRect = Rect()
        container.getBoundsInScreen(containerRect)

        // Find dominant visible page inside reel_recycler and measure viewport coverage
        var dominantPage: AccessibilityNodeInfo? = null
        var bestIntersection = 0

        for (i in 0 until container.childCount) {
            val child = container.getChild(i) ?: continue
            if (!child.isVisibleToUser) {
                child.safeRecycle()
                continue
            }
            val childRect = Rect()
            child.getBoundsInScreen(childRect)

            if (containerRect.width() > 0 && childRect.width() < (containerRect.width() * 0.70f).toInt()) {
                child.safeRecycle()
                continue
            }

            val interTop = maxOf(containerRect.top, childRect.top)
            val interBottom = minOf(containerRect.bottom, childRect.bottom)
            val interHeight = (interBottom - interTop).coerceAtLeast(0)

            if (interHeight > bestIntersection) {
                dominantPage?.safeRecycle()
                dominantPage = child
                bestIntersection = interHeight
            } else {
                child.safeRecycle()
            }
        }

        val indicesValid = event != null && event.fromIndex >= 0 && event.toIndex >= 0
        val indicesSettled = indicesValid && event!!.fromIndex == event.toIndex

        val isSettled: Boolean = if (containerRect.height() > 0 && dominantPage != null) {
            val coverage = bestIntersection.toFloat() / containerRect.height().toFloat()
            if (indicesValid) {
                (indicesSettled && coverage >= INDEX_MATCHED_COVERAGE) || coverage >= FORCE_SETTLE_COVERAGE
            } else {
                coverage >= MIN_SETTLE_COVERAGE
            }
        } else {
            indicesSettled
        }

        val signatureNode = dominantPage ?: container
        val sig = if (isSettled) extractVideoSignature(signatureNode) else ""

        dominantPage?.safeRecycle()
        container.safeRecycle()

        val settledIdx = if (isSettled && indicesSettled && event != null) event.fromIndex else -1
        return ShortInspection(
            isInShorts = true,
            isSettled = isSettled,
            settledIndex = settledIdx,
            videoSignature = sig
        )
    }

    private fun findVisibleNodeByIds(
        rootNode: AccessibilityNodeInfo,
        ids: List<String>
    ): AccessibilityNodeInfo? {
        for (id in ids) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            var found: AccessibilityNodeInfo? = null
            for (node in nodes) {
                if (found == null && node.isVisibleToUser) {
                    found = node
                } else {
                    node.safeRecycle()
                }
            }
            if (found != null) return found
        }
        return null
    }

    /**
     * Builds a stable content fingerprint (channel, title, audio, action descriptions)
     * for the active Short while ignoring dynamic playback progress / live captions.
     */
    private fun extractVideoSignature(pageNode: AccessibilityNodeInfo): String {
        val parts = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        var visited = 0

        // Enqueue direct children so we never recycle pageNode itself
        for (i in 0 until pageNode.childCount) {
            pageNode.getChild(i)?.let { queue.addLast(it) }
        }

        while (queue.isNotEmpty() && visited < 120) {
            val node = queue.removeFirst()
            visited++

            val viewId = node.viewIdResourceName ?: ""
            val cls = node.className?.toString() ?: ""

            val isVolatileNode = !node.isVisibleToUser ||
                cls.contains("SeekBar") ||
                cls.contains("ProgressBar") ||
                viewId.contains("seekbar") ||
                viewId.contains("time_bar") ||
                viewId.contains("scrubber") ||
                viewId.contains("progress") ||
                viewId.contains("subtitle") ||
                viewId.contains("caption")

            if (!isVolatileNode) {
                val text = node.text?.toString()?.trim() ?: ""
                val desc = node.contentDescription?.toString()?.trim() ?: ""

                if (text.isNotEmpty() && text.length <= 80 && !isVolatileText(text)) {
                    parts.add(text)
                }
                if (desc.isNotEmpty() && desc.length <= 100 && isUsefulDescription(desc) && !isVolatileText(desc)) {
                    parts.add(desc)
                }

                for (i in 0 until node.childCount) {
                    if (queue.size + visited < 140) {
                        node.getChild(i)?.let { queue.addLast(it) }
                    }
                }
            }

            node.safeRecycle()
            if (parts.size >= 8) break
        }

        while (queue.isNotEmpty()) {
            queue.removeFirst().safeRecycle()
        }

        return parts.joinToString("|")
    }

    private fun isUsefulDescription(desc: String): Boolean {
        val lower = desc.lowercase()
        if (BOILERPLATE_LABELS.contains(lower)) return false
        if (lower.startsWith("play") ||
            lower.startsWith("pause") ||
            lower.contains("mute") ||
            lower.contains("double tap")
        ) {
            return false
        }
        return lower.contains("like") ||
            lower.contains("comment") ||
            lower.contains("subscribe") ||
            desc.contains("@") ||
            desc.length > 16
    }

    private fun isVolatileText(value: String): Boolean {
        val lower = value.lowercase().trim()
        if (BOILERPLATE_LABELS.contains(lower)) return true
        // Ignore playback timestamps like 0:12 or 1:02:03
        return lower.matches(Regex("^\\d+(:\\d{2})+$"))
    }
}

internal fun AccessibilityNodeInfo.safeRecycle() {
    try {
        @Suppress("DEPRECATION")
        recycle()
    } catch (_: IllegalStateException) {
        // Already recycled
    }
}
