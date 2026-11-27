package io.extendedweb.aloft.lib;

import io.extendedweb.aloft.lib.colors.Colors;
import io.extendedweb.aloft.lib.lang.structure.elements.types.*;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public abstract class StyleModule {

    protected Map<Class<?>, ModuleElement> map;
    protected Map<String, String> vars = new LinkedHashMap<>();
    private IconsModule icons;

    public StyleModule() {
        map = new LinkedHashMap<>();
        // Core 37 styled elements
        map.put(AlertAloftElement.class, alertAloftElement(new ModuleElement()));
        map.put(AudioPlayerAloftElement.class, audioPlayerAloftElement(new ModuleElement()));
        map.put(BadgeAloftElement.class, badgeAloftElement(new ModuleElement()));
        map.put(ButtonAloftElement.class, buttonAloftElement(new ModuleElement()));
        map.put(CardAloftElement.class, cardAloftElement(new ModuleElement()));
        map.put(CenteredAloftElement.class, centeredAloftElement(new ModuleElement()));
        map.put(CodeBlockAloftElement.class, codeBlockAloftElement(new ModuleElement()));
        map.put(CodeLineAloftElement.class, codeLineAloftElement(new ModuleElement()));
        map.put(ColumnAloftElement.class, columnAloftElement(new ModuleElement()));
        map.put(ContainerAloftElement.class, containerAloftElement(new ModuleElement()));
        map.put(DropDownAloftElement.class, dropDownAloftElement(new ModuleElement()));
        map.put(ExpandToAloftElement.class, expandToAloftElement(new ModuleElement()));
        map.put(FilledAloftElement.class, filledAloftElement(new ModuleElement()));
        map.put(FooterAloftElement.class, footerAloftElement(new ModuleElement()));
        map.put(FrontAloftElement.class, frontAloftElement(new ModuleElement()));
        map.put(GridAloftElement.class, gridAloftElement(new ModuleElement()));
        map.put(HeaderAloftElement.class, headerAloftElement(new ModuleElement()));
        map.put(HeroAloftElement.class, heroAloftElement(new ModuleElement()));
        map.put(IconAloftElement.class, iconAloftElement(new ModuleElement()));
        map.put(IconButtonAloftElement.class, iconButtonAloftElement(new ModuleElement()));
        map.put(ImageAloftElement.class, imageAloftElement(new ModuleElement()));
        map.put(InputAloftElement.class, inputAloftElement(new ModuleElement()));
        map.put(LinkAloftElement.class, linkAloftElement(new ModuleElement()));
        map.put(NavBarAloftElement.class, navBarAloftElement(new ModuleElement()));
        map.put(PageLoaderAloftElement.class, pageLoaderAloftElement(new ModuleElement()));
        map.put(ProgressIndicatorAloftElement.class, progressIndicatorAloftElement(new ModuleElement()));
        map.put(RowAloftElement.class, rowAloftElement(new ModuleElement()));
        map.put(ScratchpadAloftElement.class, scratchpadAloftElement(new ModuleElement()));
        map.put(SectionAloftElement.class, sectionAloftElement(new ModuleElement()));
        map.put(StatAloftElement.class, statAloftElement(new ModuleElement()));
        map.put(StatGroupAloftElement.class, statGroupAloftElement(new ModuleElement()));
        map.put(TableAloftElement.class, tableAloftElement(new ModuleElement()));
        map.put(TextAloftElement.class, textAloftElement(new ModuleElement()));
        map.put(TextListAloftElement.class, textListAloftElement(new ModuleElement()));
        map.put(ThemeToggleAloftElement.class, themeToggleAloftElement(new ModuleElement()));
        map.put(VectorAloftElement.class, vectorAloftElement(new ModuleElement()));
        map.put(VideoAloftElement.class, videoAloftElement(new ModuleElement()));

        // Aloft OS UI Phase 2 elements (Radix + Win11 + macOS/iOS)
        map.put(SpacerAloftElement.class, spacerAloftElement(new ModuleElement()));
        map.put(SeparatorAloftElement.class, separatorAloftElement(new ModuleElement()));
        map.put(ScrollAreaAloftElement.class, scrollAreaAloftElement(new ModuleElement()));
        map.put(AspectRatioAloftElement.class, aspectRatioAloftElement(new ModuleElement()));
        map.put(SplitViewAloftElement.class, splitViewAloftElement(new ModuleElement()));
        map.put(TitleBarAloftElement.class, titleBarAloftElement(new ModuleElement()));
        map.put(LabelAloftElement.class, labelAloftElement(new ModuleElement()));
        map.put(QuoteAloftElement.class, quoteAloftElement(new ModuleElement()));
        map.put(KbdAloftElement.class, kbdAloftElement(new ModuleElement()));
        map.put(ToggleButtonAloftElement.class, toggleButtonAloftElement(new ModuleElement()));
        map.put(SegmentedControlAloftElement.class, segmentedControlAloftElement(new ModuleElement()));
        map.put(TextAreaAloftElement.class, textAreaAloftElement(new ModuleElement()));
        map.put(NumberBoxAloftElement.class, numberBoxAloftElement(new ModuleElement()));
        map.put(CheckboxAloftElement.class, checkboxAloftElement(new ModuleElement()));
        map.put(SwitchAloftElement.class, switchAloftElement(new ModuleElement()));
        map.put(RadioGroupAloftElement.class, radioGroupAloftElement(new ModuleElement()));
        map.put(SliderAloftElement.class, sliderAloftElement(new ModuleElement()));
        map.put(RatingAloftElement.class, ratingAloftElement(new ModuleElement()));
        map.put(NavigationViewAloftElement.class, navigationViewAloftElement(new ModuleElement()));
        map.put(TabBarAloftElement.class, tabBarAloftElement(new ModuleElement()));
        map.put(TabsAloftElement.class, tabsAloftElement(new ModuleElement()));
        map.put(BreadcrumbBarAloftElement.class, breadcrumbBarAloftElement(new ModuleElement()));
        map.put(CommandBarAloftElement.class, commandBarAloftElement(new ModuleElement()));
        map.put(MenubarAloftElement.class, menubarAloftElement(new ModuleElement()));
        map.put(PipsPagerAloftElement.class, pipsPagerAloftElement(new ModuleElement()));
        map.put(DataListAloftElement.class, dataListAloftElement(new ModuleElement()));
        map.put(TreeViewAloftElement.class, treeViewAloftElement(new ModuleElement()));
        map.put(AccordionAloftElement.class, accordionAloftElement(new ModuleElement()));
        map.put(AvatarAloftElement.class, avatarAloftElement(new ModuleElement()));
        map.put(DialogAloftElement.class, dialogAloftElement(new ModuleElement()));
        map.put(SheetAloftElement.class, sheetAloftElement(new ModuleElement()));
        map.put(PopoverAloftElement.class, popoverAloftElement(new ModuleElement()));
        map.put(MenuAloftElement.class, menuAloftElement(new ModuleElement()));
        map.put(TooltipAloftElement.class, tooltipAloftElement(new ModuleElement()));
        map.put(GaugeAloftElement.class, gaugeAloftElement(new ModuleElement()));
        map.put(SkeletonAloftElement.class, skeletonAloftElement(new ModuleElement()));

        // Phase 3 Built-In Composite OS Components
        map.put(SplitButtonAloftElement.class, splitButtonAloftElement(new ModuleElement()));
        map.put(DropDownButtonAloftElement.class, dropDownButtonAloftElement(new ModuleElement()));
        map.put(AutoSuggestBoxAloftElement.class, autoSuggestBoxAloftElement(new ModuleElement()));
        map.put(DatePickerAloftElement.class, datePickerAloftElement(new ModuleElement()));
        map.put(ColorPickerAloftElement.class, colorPickerAloftElement(new ModuleElement()));
        map.put(FormAloftElement.class, formAloftElement(new ModuleElement()));
        map.put(AlertDialogAloftElement.class, alertDialogAloftElement(new ModuleElement()));
        map.put(TeachingTipAloftElement.class, teachingTipAloftElement(new ModuleElement()));
        map.put(HoverCardAloftElement.class, hoverCardAloftElement(new ModuleElement()));
        map.put(ToastAloftElement.class, toastAloftElement(new ModuleElement()));
        map.put(RichTextAreaAloftElement.class, richTextAreaAloftElement(new ModuleElement()));

        registerFonts();
        registerVariables();
    }

    public String rootVars() {
        StringBuilder builder = new StringBuilder();
        builder.append(":root { ");
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            builder.append("--").append(entry.getKey()).append(": ").append(entry.getValue()).append("; ");
        }
        builder.append("}");
        return builder.toString();
    }

    public Map<String, String> getVars() { return Collections.unmodifiableMap(vars); }
    public Map<Class<?>, ModuleElement> getElements() { return Collections.unmodifiableMap(map); }
    public String getCssResourcePath() { return null; }
    public String getThemesCssResourcePath() { return null; }
    public String getJsResourcePath() { return null; }
    public String getFontCssResourcePath() { return null; }
    public String icon(String key) { return icons == null ? "" : icons.v(key); }
    public ModuleElement get(Class<?> c) { return map.get(c); }
    public void setIcons(IconsModule icons) { this.icons = icons; }

    protected abstract void registerVariables();
    protected abstract void registerFonts();
    public abstract void registerColors(Colors colors);

    protected abstract ModuleElement alertAloftElement(ModuleElement element);
    protected abstract ModuleElement audioPlayerAloftElement(ModuleElement element);
    protected abstract ModuleElement badgeAloftElement(ModuleElement element);
    protected abstract ModuleElement buttonAloftElement(ModuleElement element);
    protected abstract ModuleElement cardAloftElement(ModuleElement element);
    protected abstract ModuleElement centeredAloftElement(ModuleElement element);
    protected abstract ModuleElement codeBlockAloftElement(ModuleElement element);
    protected abstract ModuleElement codeLineAloftElement(ModuleElement element);
    protected abstract ModuleElement columnAloftElement(ModuleElement element);
    protected abstract ModuleElement containerAloftElement(ModuleElement element);
    protected abstract ModuleElement dropDownAloftElement(ModuleElement element);
    protected abstract ModuleElement expandToAloftElement(ModuleElement element);
    protected abstract ModuleElement filledAloftElement(ModuleElement element);
    protected abstract ModuleElement footerAloftElement(ModuleElement element);
    protected abstract ModuleElement frontAloftElement(ModuleElement element);
    protected abstract ModuleElement gridAloftElement(ModuleElement element);
    protected abstract ModuleElement headerAloftElement(ModuleElement element);
    protected abstract ModuleElement heroAloftElement(ModuleElement element);
    protected abstract ModuleElement iconAloftElement(ModuleElement element);
    protected abstract ModuleElement iconButtonAloftElement(ModuleElement element);
    protected abstract ModuleElement imageAloftElement(ModuleElement element);
    protected abstract ModuleElement inputAloftElement(ModuleElement element);
    protected abstract ModuleElement linkAloftElement(ModuleElement element);
    protected abstract ModuleElement navBarAloftElement(ModuleElement element);
    protected abstract ModuleElement pageLoaderAloftElement(ModuleElement element);
    protected abstract ModuleElement progressIndicatorAloftElement(ModuleElement element);
    protected abstract ModuleElement rowAloftElement(ModuleElement element);
    protected abstract ModuleElement scratchpadAloftElement(ModuleElement element);
    protected abstract ModuleElement sectionAloftElement(ModuleElement element);
    protected abstract ModuleElement statAloftElement(ModuleElement element);
    protected abstract ModuleElement statGroupAloftElement(ModuleElement element);
    protected abstract ModuleElement tableAloftElement(ModuleElement element);
    protected abstract ModuleElement textAloftElement(ModuleElement element);
    protected abstract ModuleElement textListAloftElement(ModuleElement element);
    protected abstract ModuleElement themeToggleAloftElement(ModuleElement element);
    protected abstract ModuleElement vectorAloftElement(ModuleElement element);
    protected abstract ModuleElement videoAloftElement(ModuleElement element);

    // Phase 2 OS elements (default no-op for custom user subclasses; fully implemented in DefaultModule)
    protected ModuleElement spacerAloftElement(ModuleElement e) { return e; }
    protected ModuleElement separatorAloftElement(ModuleElement e) { return e; }
    protected ModuleElement scrollAreaAloftElement(ModuleElement e) { return e; }
    protected ModuleElement aspectRatioAloftElement(ModuleElement e) { return e; }
    protected ModuleElement splitViewAloftElement(ModuleElement e) { return e; }
    protected ModuleElement titleBarAloftElement(ModuleElement e) { return e; }
    protected ModuleElement labelAloftElement(ModuleElement e) { return e; }
    protected ModuleElement quoteAloftElement(ModuleElement e) { return e; }
    protected ModuleElement kbdAloftElement(ModuleElement e) { return e; }
    protected ModuleElement toggleButtonAloftElement(ModuleElement e) { return e; }
    protected ModuleElement segmentedControlAloftElement(ModuleElement e) { return e; }
    protected ModuleElement textAreaAloftElement(ModuleElement e) { return e; }
    protected ModuleElement numberBoxAloftElement(ModuleElement e) { return e; }
    protected ModuleElement checkboxAloftElement(ModuleElement e) { return e; }
    protected ModuleElement switchAloftElement(ModuleElement e) { return e; }
    protected ModuleElement radioGroupAloftElement(ModuleElement e) { return e; }
    protected ModuleElement sliderAloftElement(ModuleElement e) { return e; }
    protected ModuleElement ratingAloftElement(ModuleElement e) { return e; }
    protected ModuleElement navigationViewAloftElement(ModuleElement e) { return e; }
    protected ModuleElement tabBarAloftElement(ModuleElement e) { return e; }
    protected ModuleElement tabsAloftElement(ModuleElement e) { return e; }
    protected ModuleElement breadcrumbBarAloftElement(ModuleElement e) { return e; }
    protected ModuleElement commandBarAloftElement(ModuleElement e) { return e; }
    protected ModuleElement menubarAloftElement(ModuleElement e) { return e; }
    protected ModuleElement pipsPagerAloftElement(ModuleElement e) { return e; }
    protected ModuleElement dataListAloftElement(ModuleElement e) { return e; }
    protected ModuleElement treeViewAloftElement(ModuleElement e) { return e; }
    protected ModuleElement accordionAloftElement(ModuleElement e) { return e; }
    protected ModuleElement avatarAloftElement(ModuleElement e) { return e; }
    protected ModuleElement dialogAloftElement(ModuleElement e) { return e; }
    protected ModuleElement sheetAloftElement(ModuleElement e) { return e; }
    protected ModuleElement popoverAloftElement(ModuleElement e) { return e; }
    protected ModuleElement menuAloftElement(ModuleElement e) { return e; }
    protected ModuleElement tooltipAloftElement(ModuleElement e) { return e; }
    protected ModuleElement gaugeAloftElement(ModuleElement e) { return e; }
    protected ModuleElement skeletonAloftElement(ModuleElement e) { return e; }

    // Phase 3 Composite OS Components
    protected ModuleElement splitButtonAloftElement(ModuleElement e) { return e; }
    protected ModuleElement dropDownButtonAloftElement(ModuleElement e) { return e; }
    protected ModuleElement autoSuggestBoxAloftElement(ModuleElement e) { return e; }
    protected ModuleElement datePickerAloftElement(ModuleElement e) { return e; }
    protected ModuleElement colorPickerAloftElement(ModuleElement e) { return e; }
    protected ModuleElement formAloftElement(ModuleElement e) { return e; }
    protected ModuleElement alertDialogAloftElement(ModuleElement e) { return e; }
    protected ModuleElement teachingTipAloftElement(ModuleElement e) { return e; }
    protected ModuleElement hoverCardAloftElement(ModuleElement e) { return e; }
    protected ModuleElement toastAloftElement(ModuleElement e) { return e; }
    protected ModuleElement richTextAreaAloftElement(ModuleElement e) { return e; }
}
