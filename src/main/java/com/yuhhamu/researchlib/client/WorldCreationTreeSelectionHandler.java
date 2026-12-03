package com.yuhhamu.researchlib.client;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.tree.PendingWorldTreeSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Adds the §13.5 world-creation tree-selection button to vanilla's {@code CreateWorldScreen}.
 *
 * <p><b>Chosen implementation approach (design doc §13.5's open item)</b>: rather than integrating
 * into whatever internal tab/layout system {@code CreateWorldScreen} happens to use in 1.20.1, this
 * hooks Forge's version-stable {@code ScreenEvent.Init.Post} to add one extra standalone
 * {@link Button} to the already-fully-initialized screen. Clicking it navigates to
 * {@link ResearchTreeSelectionScreen}, a completely separate screen (not a tab), which returns to
 * this same {@code CreateWorldScreen} instance on "Done".</p>
 *
 * <p><b>Tab-aware visibility (§34, 2026-08-17 follow-up to the §33 placement fix)</b>: the user
 * reported that a button which is always visible regardless of which of {@code CreateWorldScreen}'s
 * three tabs ("Game"/"World"/"More") is currently active looks like it "floats" disconnected from
 * the rest of the UI - vanilla's own "Select Data Packs" button only appears while the "More" tab is
 * selected. To match that, this class now attempts to detect the screen's currently active tab and
 * only shows the button while the "More" tab ({@code CreateWorldScreen.MoreTab}) is selected.</p>
 *
 * <p>Detection is done via reflection, but deliberately minimizes what it depends on:</p>
 * <ul>
 *   <li>The only reflective step is locating the (private) field on {@code CreateWorldScreen} that
 *   holds its {@link TabManager} - found by scanning {@code CreateWorldScreen.class.getDeclaredFields()}
 *   for the unique field whose <em>type</em> is {@code TabManager}, not by hardcoding a field name.
 *   This is deliberately more resilient than a name-based lookup: {@code TabManager} is a small,
 *   single-purpose, publicly-typed field in a screen that (per real bytecode inspection performed
 *   this session against the project's actual compiled 1.20.1/Forge 47.4.6 dependency jar via
 *   {@code diagnostics_verifyMixinTarget}) has exactly one field of that type, so the type-based
 *   search is unambiguous today and only breaks if Mojang adds a second {@code TabManager}-typed
 *   field to the class (in which case detection safely disables itself - see below - rather than
 *   guessing wrong).</li>
 *   <li>Once the field is found, everything else is ordinary, compile-time-checked code:
 *   {@link TabManager#getCurrentTab()} is a public method (confirmed to exist via the same bytecode
 *   inspection) that returns the public {@link Tab} interface. The only further reflection is
 *   comparing the returned tab's runtime {@code getClass().getSimpleName()} against the literal
 *   string {@code "MoreTab"}, because {@code CreateWorldScreen.MoreTab} is a package-private inner
 *   class of a vanilla class in a different package and so cannot be referenced by type from mod
 *   code at all - a simple-name string comparison is the only option, and its existence as an inner
 *   class of {@code CreateWorldScreen} named exactly {@code MoreTab} was independently confirmed via
 *   the same bytecode inspection this session (not just documentation).</li>
 * </ul>
 *
 * <p><b>Failure handling</b>: every reflective step is wrapped so a failure (field not found,
 * exactly one match not found, {@code SecurityException}, or any other {@code Throwable} when
 * reading the field / calling {@code getCurrentTab()}) permanently disables tab-aware visibility for
 * the rest of the client session and logs a single {@code WARN}, falling back to the previous,
 * always-visible behaviour (positioned in the same spot). The button can therefore never fail to
 * render or throw because of this feature - at worst it degrades back to §33's "always shown"
 * behaviour, which is known to work.</p>
 *
 * <p><b>What this session could <em>not</em> verify directly</b>: this project's automated test
 * instance is a headless {@code PACKAGED_SERVER}, and {@code WorldCreationTreeSelectionHandler} is
 * registered with {@code Dist.CLIENT} - Forge never loads this class at all on a dedicated/packaged
 * server, so no amount of server-log checking can prove the reflection succeeds or that the button
 * actually appears/disappears when switching tabs in a live client. The class/method existence
 * claims above were checked against the real compiled game+Forge jar via ASM bytecode inspection
 * (stronger evidence than documentation alone), and the whole feature compiles against that same
 * real classpath (a wrong method signature would fail the build), but the end-to-end interactive
 * behaviour still needs a real player opening the world-creation screen to confirm - see the design
 * doc's "user should verify" section for this change.</p>
 *
 * <p><b>Placement (§35, 2026-08-17 follow-up)</b>: the user asked for the button to sit as a true
 * "4th button" directly beneath vanilla's "Data Packs" button, at the exact same width/height as the
 * "Game Rules"/"Experimental Features"/"Data Packs" column above it, rather than floating in its own
 * spot at a hardcoded size. {@link #alignToVanillaMoreTabButtons(CreateWorldScreen)} does this
 * dynamically every frame the button is visible, by reading the real bounds of those three vanilla
 * buttons off {@link CreateWorldScreen#children()} (all ordinary public API - no reflection needed
 * for this part) and placing this button directly below them with the same width/height and the same
 * vertical spacing they use between each other. Until that lookup first succeeds (or if it never
 * does, e.g. some future Mojang layout change), the button falls back to an approximate hardcoded
 * "4th row" position/size ({@link #FALLBACK_BUTTON_WIDTH} etc., eyeballed from a user screenshot of
 * the real layout) so it never regresses to being unpositioned or unusably tiny/wide.</p>
 *
 * <p>Also clears any in-progress {@link PendingWorldTreeSelection} whenever the player backs out of
 * the world-creation flow entirely (returns to {@link TitleScreen} or {@link SelectWorldScreen}) -
 * see that class's Javadoc for why this matters.</p>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class WorldCreationTreeSelectionHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int BUTTON_HEIGHT = 20;
    private static final int CONTENT_TOP_MARGIN = 36;

    /**
     * Approximate width/row-spacing of vanilla's "Game Rules"/"Experimental Features"/"Data Packs"
     * button column in the "More" tab, eyeballed from a user-provided screenshot. Used only as the
     * initial/fallback bounds before {@link #alignToVanillaMoreTabButtons(CreateWorldScreen)} can
     * locate (and exactly match) the real vanilla buttons - see that method's Javadoc.
     */
    private static final int FALLBACK_BUTTON_WIDTH = 310;
    private static final int FALLBACK_ROW_SPACING = BUTTON_HEIGHT + 4;

    /**
     * The button + its owning screen currently being kept up to date by
     * {@link #onScreenRenderPre(ScreenEvent.Render.Pre)}. There is at most one {@code CreateWorldScreen}
     * open at a time (singleplayer only), so a pair of static fields is sufficient - the same pattern
     * already used by {@link PendingWorldTreeSelection}.
     */
    private static Button activeButton;
    private static CreateWorldScreen activeScreen;

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof TitleScreen || event.getScreen() instanceof SelectWorldScreen) {
            PendingWorldTreeSelection.discardInProgress();
            activeButton = null;
            activeScreen = null;
            return;
        }
        if (!(event.getScreen() instanceof CreateWorldScreen createWorldScreen)) {
            return;
        }

        int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();

        int x = screenWidth / 2 - FALLBACK_BUTTON_WIDTH / 2;
        int y = CONTENT_TOP_MARGIN + 3 * FALLBACK_ROW_SPACING;

        Button button = Button.builder(Component.translatable("gui.research_lib.tree_selection.button"),
                        b -> Minecraft.getInstance().setScreen(new ResearchTreeSelectionScreen(createWorldScreen)))
                .bounds(x, y, FALLBACK_BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        // If tab-detection is unavailable, fall back to §33's always-visible behaviour.
        button.visible = !MoreTabDetector.isAvailable() || MoreTabDetector.isMoreTabActive(createWorldScreen);

        event.addListener(button);
        activeButton = button;
        activeScreen = createWorldScreen;

        // Try to snap to the real vanilla button column right away too, in case "More" happens to be
        // the tab that is already active when the screen first opens.
        alignToVanillaMoreTabButtons(createWorldScreen);
    }

    /**
     * Fires every frame the screen is rendered. {@code CreateWorldScreen} does not re-fire
     * {@code ScreenEvent.Init.Post} when the player switches tabs (only vanilla's own tab-internal
     * layout changes), so per-frame visibility polling here - rather than a one-shot check at
     * {@code Init.Post} time - is what makes the button actually hide/show as the player switches
     * tabs rather than only reflecting whichever tab happened to be active when the screen first
     * opened. The same per-frame timing is reused to keep the button's position/size aligned to the
     * real vanilla button column (see {@link #alignToVanillaMoreTabButtons(CreateWorldScreen)}),
     * since that column also only exists in {@code CreateWorldScreen#children()} while "More" is the
     * active tab.
     */
    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        if (activeButton == null || activeScreen == null || event.getScreen() != activeScreen) {
            return;
        }
        if (MoreTabDetector.isAvailable()) {
            activeButton.visible = MoreTabDetector.isMoreTabActive(activeScreen);
        }
        if (activeButton.visible) {
            alignToVanillaMoreTabButtons(activeScreen);
        }
    }

    /**
     * Best-effort repositioning/resizing of the tree-selection button so it sits directly below
     * vanilla's "Data Packs" button, at the exact same width/height as the "Game Rules"/"Experimental
     * Features"/"Data Packs" column above it (§35: "place it as a 4th button, same size, directly
     * below Data Packs").
     *
     * <p>Unlike {@link MoreTabDetector}, this needs no reflection at all: {@link
     * CreateWorldScreen#children()} (inherited from {@link net.minecraft.client.gui.screens.Screen})
     * and every getter used below ({@code getX}/{@code getY}/{@code getWidth}/{@code getHeight} on
     * {@link AbstractWidget}) are ordinary public API, individually confirmed to exist on the real
     * compiled 1.20.1/Forge 47.4.6 classpath via {@code diagnostics_verifyMixinTarget} this session.
     * While the "More" tab is the active tab, {@link TabManager} has already added that tab's widgets
     * - including vanilla's "Game Rules"/"Experimental Features"/"Data Packs" buttons - to
     * {@code screen.children()}, so no fragile lookup by translation key or field name is needed:
     * this simply groups all child widgets sharing the same X coordinate (vanilla centers all three
     * in a single column) and picks the largest such group. That group is the 3-button column and
     * nothing else, because the screen's own "Create New World"/"Cancel" footer buttons sit
     * side-by-side at different X values and the tab-navigation buttons are laid out horizontally
     * too, so neither forms a same-X group of its own.</p>
     *
     * <p>If, for any reason (a future Mojang layout change, the tab not being fully populated yet,
     * etc.), fewer than two same-X widgets are found, or their widths/heights are not uniform, this
     * leaves the button's current bounds untouched - it never throws, and at worst the button keeps
     * its last known (or the hardcoded {@link #FALLBACK_BUTTON_WIDTH}-based) position/size instead of
     * the exact vanilla-aligned one.</p>
     */
    private static void alignToVanillaMoreTabButtons(CreateWorldScreen screen) {
        try {
            Map<Integer, List<AbstractWidget>> widgetsByX = new HashMap<>();
            for (GuiEventListener listener : screen.children()) {
                if (listener == activeButton || !(listener instanceof AbstractWidget widget)) {
                    continue;
                }
                widgetsByX.computeIfAbsent(widget.getX(), unused -> new ArrayList<>()).add(widget);
            }

            List<AbstractWidget> column = null;
            for (List<AbstractWidget> group : widgetsByX.values()) {
                if (group.size() >= 2 && (column == null || group.size() > column.size())) {
                    column = group;
                }
            }
            if (column == null) {
                return;
            }

            column.sort(Comparator.comparingInt(AbstractWidget::getY));
            int width = column.get(0).getWidth();
            int height = column.get(0).getHeight();
            for (AbstractWidget widget : column) {
                if (widget.getWidth() != width || widget.getHeight() != height) {
                    // Not a uniform button column (e.g. accidentally picked up unrelated widgets) -
                    // bail out rather than apply a nonsensical size.
                    return;
                }
            }

            AbstractWidget bottomMost = column.get(column.size() - 1);
            int spacing = bottomMost.getY() - column.get(column.size() - 2).getY();

            activeButton.setX(bottomMost.getX());
            activeButton.setWidth(width);
            activeButton.setHeight(height);
            activeButton.setY(bottomMost.getY() + spacing);
        } catch (Throwable t) {
            LOGGER.warn("research_lib: could not align tree-selection button to CreateWorldScreen's "
                    + "vanilla \"More\" tab button column, keeping previous position/size", t);
        }
    }

    /**
     * Self-contained, defensive lookup of {@code CreateWorldScreen}'s active tab - see the class
     * Javadoc's "Tab-aware visibility" section for the full reasoning. Never throws: every public
     * method here either returns a real answer or silently disables itself and reports "unavailable"
     * from then on.
     */
    private static final class MoreTabDetector {

        private static boolean attempted = false;
        private static Field tabManagerField;

        static synchronized boolean isAvailable() {
            ensureAttempted();
            return tabManagerField != null;
        }

        static boolean isMoreTabActive(CreateWorldScreen screen) {
            Field field = tabManagerField;
            if (field == null) {
                return true;
            }
            try {
                Object value = field.get(screen);
                if (!(value instanceof TabManager tabManager)) {
                    return true;
                }
                Tab current = tabManager.getCurrentTab();
                return current != null && "MoreTab".equals(current.getClass().getSimpleName());
            } catch (Throwable t) {
                LOGGER.warn("research_lib: CreateWorldScreen tab detection failed at read time, "
                        + "falling back to always-visible tree-selection button for this session", t);
                tabManagerField = null;
                return true;
            }
        }

        private static synchronized void ensureAttempted() {
            if (attempted) {
                return;
            }
            attempted = true;
            try {
                Field match = null;
                int matchCount = 0;
                for (Field candidate : CreateWorldScreen.class.getDeclaredFields()) {
                    if (candidate.getType() == TabManager.class) {
                        match = candidate;
                        matchCount++;
                    }
                }
                if (matchCount == 1) {
                    match.setAccessible(true);
                    tabManagerField = match;
                } else {
                    LOGGER.warn("research_lib: expected exactly one TabManager-typed field on "
                            + "CreateWorldScreen, found " + matchCount
                            + " - tree-selection button will always be shown regardless of active tab");
                }
            } catch (Throwable t) {
                LOGGER.warn("research_lib: could not locate CreateWorldScreen's TabManager field via "
                        + "reflection - tree-selection button will always be shown regardless of active tab", t);
            }
        }

        private MoreTabDetector() {
        }
    }

    private WorldCreationTreeSelectionHandler() {
    }
}
