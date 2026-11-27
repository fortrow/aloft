package io.extendedweb.aloft.server.compiler.compile.base.register;

import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.elements.types.*;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftBuiltInComponentClass;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftComponentClass;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class ComponentObjectRegister {

    private final Map<String, AloftComponentClass> classes = new LinkedHashMap<>();

    public ComponentObjectRegister() { }

    public void registerBuiltin(CompiledObjectsRegister register) {
        // Typography & inline elements
        put("Text", new AloftBuiltInComponentClass(TextAloftElement.class));
        put("Header", new AloftBuiltInComponentClass(HeaderAloftElement.class));
        put("Heading", new AloftBuiltInComponentClass(HeaderAloftElement.class));
        put("Label", new AloftBuiltInComponentClass(LabelAloftElement.class));
        put("Quote", new AloftBuiltInComponentClass(QuoteAloftElement.class));
        put("Blockquote", new AloftBuiltInComponentClass(QuoteAloftElement.class));
        put("Kbd", new AloftBuiltInComponentClass(KbdAloftElement.class));
        put("Badge", new AloftBuiltInComponentClass(BadgeAloftElement.class));
        put("InfoBadge", new AloftBuiltInComponentClass(BadgeAloftElement.class));
        put("Link", new AloftBuiltInComponentClass(LinkAloftElement.class));
        put("Button", new AloftBuiltInComponentClass(ButtonAloftElement.class));
        put("Icon", new AloftBuiltInComponentClass(IconAloftElement.class));
        put("IconButton", new AloftBuiltInComponentClass(IconButtonAloftElement.class));
        put("ToggleButton", new AloftBuiltInComponentClass(ToggleButtonAloftElement.class));
        put("Toggle", new AloftBuiltInComponentClass(ToggleButtonAloftElement.class));
        put("SegmentedControl", new AloftBuiltInComponentClass(SegmentedControlAloftElement.class));
        put("ToggleGroup", new AloftBuiltInComponentClass(SegmentedControlAloftElement.class));
        put("Vector", new AloftBuiltInComponentClass(VectorAloftElement.class));

        // Layout, windows & structural primitives
        put("Container", new AloftBuiltInComponentClass(ContainerAloftElement.class));
        put("Box", new AloftBuiltInComponentClass(ContainerAloftElement.class));
        put("Section", new AloftBuiltInComponentClass(SectionAloftElement.class));
        put("Row", new AloftBuiltInComponentClass(RowAloftElement.class));
        put("HStack", new AloftBuiltInComponentClass(RowAloftElement.class));
        put("Column", new AloftBuiltInComponentClass(ColumnAloftElement.class));
        put("VStack", new AloftBuiltInComponentClass(ColumnAloftElement.class));
        put("Grid", new AloftBuiltInComponentClass(GridAloftElement.class));
        put("Centered", new AloftBuiltInComponentClass(CenteredAloftElement.class));
        put("Filled", new AloftBuiltInComponentClass(FilledAloftElement.class));
        put("ExpandTo", new AloftBuiltInComponentClass(ExpandToAloftElement.class));
        put("Spacer", new AloftBuiltInComponentClass(SpacerAloftElement.class));
        put("Separator", new AloftBuiltInComponentClass(SeparatorAloftElement.class));
        put("Divider", new AloftBuiltInComponentClass(SeparatorAloftElement.class));
        put("ScrollArea", new AloftBuiltInComponentClass(ScrollAreaAloftElement.class));
        put("ScrollView", new AloftBuiltInComponentClass(ScrollAreaAloftElement.class));
        put("AspectRatio", new AloftBuiltInComponentClass(AspectRatioAloftElement.class));
        put("SplitView", new AloftBuiltInComponentClass(SplitViewAloftElement.class));
        put("NavigationSplitView", new AloftBuiltInComponentClass(SplitViewAloftElement.class));
        put("TitleBar", new AloftBuiltInComponentClass(TitleBarAloftElement.class));
        put("Slot", new AloftBuiltInComponentClass(SlotAloftElement.class));
        put("PageContent", new AloftBuiltInComponentClass(SlotAloftElement.class));

        // Navigation, OS shells, hero, cards, metrics, code & feedback
        put("NavigationView", new AloftBuiltInComponentClass(NavigationViewAloftElement.class));
        put("AppShell", new AloftBuiltInComponentClass(NavigationViewAloftElement.class));
        put("Sidebar", new AloftBuiltInComponentClass(NavigationViewAloftElement.class));
        put("NavBar", new AloftBuiltInComponentClass(NavBarAloftElement.class));
        put("TopBar", new AloftBuiltInComponentClass(NavBarAloftElement.class));
        put("TabBar", new AloftBuiltInComponentClass(TabBarAloftElement.class));
        put("BottomNav", new AloftBuiltInComponentClass(TabBarAloftElement.class));
        put("Tabs", new AloftBuiltInComponentClass(TabsAloftElement.class));
        put("TabView", new AloftBuiltInComponentClass(TabsAloftElement.class));
        put("Pivot", new AloftBuiltInComponentClass(TabsAloftElement.class));
        put("BreadcrumbBar", new AloftBuiltInComponentClass(BreadcrumbBarAloftElement.class));
        put("Breadcrumbs", new AloftBuiltInComponentClass(BreadcrumbBarAloftElement.class));
        put("CommandBar", new AloftBuiltInComponentClass(CommandBarAloftElement.class));
        put("Toolbar", new AloftBuiltInComponentClass(CommandBarAloftElement.class));
        put("Menubar", new AloftBuiltInComponentClass(MenubarAloftElement.class));
        put("PipsPager", new AloftBuiltInComponentClass(PipsPagerAloftElement.class));
        put("Pagination", new AloftBuiltInComponentClass(PipsPagerAloftElement.class));
        put("Footer", new AloftBuiltInComponentClass(FooterAloftElement.class));
        put("Hero", new AloftBuiltInComponentClass(HeroAloftElement.class));
        put("Card", new AloftBuiltInComponentClass(CardAloftElement.class));
        put("StatGroup", new AloftBuiltInComponentClass(StatGroupAloftElement.class));
        put("Stat", new AloftBuiltInComponentClass(StatAloftElement.class));
        put("CodeBlock", new AloftBuiltInComponentClass(CodeBlockAloftElement.class));
        put("CodeLine", new AloftBuiltInComponentClass(CodeLineAloftElement.class));
        put("Code", new AloftBuiltInComponentClass(CodeLineAloftElement.class));
        put("Alert", new AloftBuiltInComponentClass(AlertAloftElement.class));
        put("Callout", new AloftBuiltInComponentClass(AlertAloftElement.class));
        put("InfoBar", new AloftBuiltInComponentClass(AlertAloftElement.class));

        // Forms & theme controls
        put("Input", new AloftBuiltInComponentClass(InputAloftElement.class));
        put("InputBox", new AloftBuiltInComponentClass(InputAloftElement.class));
        put("TextField", new AloftBuiltInComponentClass(InputAloftElement.class));
        put("TextBox", new AloftBuiltInComponentClass(InputAloftElement.class));
        put("TextArea", new AloftBuiltInComponentClass(TextAreaAloftElement.class));
        put("TextEditor", new AloftBuiltInComponentClass(TextAreaAloftElement.class));
        put("RichTextArea", new AloftBuiltInComponentClass(RichTextAreaAloftElement.class));
        put("RichEditBox", new AloftBuiltInComponentClass(RichTextAreaAloftElement.class));
        put("RichTextEditor", new AloftBuiltInComponentClass(RichTextAreaAloftElement.class));
        put("NumberBox", new AloftBuiltInComponentClass(NumberBoxAloftElement.class));
        put("Stepper", new AloftBuiltInComponentClass(NumberBoxAloftElement.class));
        put("Checkbox", new AloftBuiltInComponentClass(CheckboxAloftElement.class));
        put("Switch", new AloftBuiltInComponentClass(SwitchAloftElement.class));
        put("RadioGroup", new AloftBuiltInComponentClass(RadioGroupAloftElement.class));
        put("Radio", new AloftBuiltInComponentClass(RadioGroupAloftElement.class));
        put("Slider", new AloftBuiltInComponentClass(SliderAloftElement.class));
        put("Rating", new AloftBuiltInComponentClass(RatingAloftElement.class));
        put("RatingControl", new AloftBuiltInComponentClass(RatingAloftElement.class));
        put("DropDown", new AloftBuiltInComponentClass(DropDownAloftElement.class));
        put("Select", new AloftBuiltInComponentClass(DropDownAloftElement.class));
        put("ComboBox", new AloftBuiltInComponentClass(DropDownAloftElement.class));
        put("ThemeToggle", new AloftBuiltInComponentClass(ThemeToggleAloftElement.class));
        put("ThemeSelector", new AloftBuiltInComponentClass(ThemeToggleAloftElement.class));

        // Data display, media, loading & overlays
        put("Image", new AloftBuiltInComponentClass(ImageAloftElement.class));
        put("Avatar", new AloftBuiltInComponentClass(AvatarAloftElement.class));
        put("PersonPicture", new AloftBuiltInComponentClass(AvatarAloftElement.class));
        put("Table", new AloftBuiltInComponentClass(TableAloftElement.class));
        put("DataGrid", new AloftBuiltInComponentClass(TableAloftElement.class));
        put("DataList", new AloftBuiltInComponentClass(DataListAloftElement.class));
        put("KeyValueList", new AloftBuiltInComponentClass(DataListAloftElement.class));
        put("TreeView", new AloftBuiltInComponentClass(TreeViewAloftElement.class));
        put("Accordion", new AloftBuiltInComponentClass(AccordionAloftElement.class));
        put("Expander", new AloftBuiltInComponentClass(AccordionAloftElement.class));
        put("DisclosureGroup", new AloftBuiltInComponentClass(AccordionAloftElement.class));
        put("TextList", new AloftBuiltInComponentClass(TextListAloftElement.class));
        put("List", new AloftBuiltInComponentClass(TextListAloftElement.class));
        put("ProgressIndicator", new AloftBuiltInComponentClass(ProgressIndicatorAloftElement.class));
        put("Progress", new AloftBuiltInComponentClass(ProgressIndicatorAloftElement.class));
        put("ProgressBar", new AloftBuiltInComponentClass(ProgressIndicatorAloftElement.class));
        put("PageLoader", new AloftBuiltInComponentClass(PageLoaderAloftElement.class));
        put("Loader", new AloftBuiltInComponentClass(PageLoaderAloftElement.class));
        put("Spinner", new AloftBuiltInComponentClass(PageLoaderAloftElement.class));
        put("ProgressRing", new AloftBuiltInComponentClass(PageLoaderAloftElement.class));
        put("Gauge", new AloftBuiltInComponentClass(GaugeAloftElement.class));
        put("Skeleton", new AloftBuiltInComponentClass(SkeletonAloftElement.class));
        put("AudioPlayer", new AloftBuiltInComponentClass(AudioPlayerAloftElement.class));
        put("Audio", new AloftBuiltInComponentClass(AudioPlayerAloftElement.class));
        put("Video", new AloftBuiltInComponentClass(VideoAloftElement.class));
        put("Scratchpad", new AloftBuiltInComponentClass(ScratchpadAloftElement.class));
        put("Canvas", new AloftBuiltInComponentClass(ScratchpadAloftElement.class));
        put("Front", new AloftBuiltInComponentClass(FrontAloftElement.class));
        put("Overlay", new AloftBuiltInComponentClass(FrontAloftElement.class));
        put("Stack", new AloftBuiltInComponentClass(FrontAloftElement.class));
        put("ZStack", new AloftBuiltInComponentClass(FrontAloftElement.class));
        put("Dialog", new AloftBuiltInComponentClass(DialogAloftElement.class));
        put("Modal", new AloftBuiltInComponentClass(DialogAloftElement.class));
        put("ContentDialog", new AloftBuiltInComponentClass(DialogAloftElement.class));
        put("Sheet", new AloftBuiltInComponentClass(SheetAloftElement.class));
        put("Drawer", new AloftBuiltInComponentClass(SheetAloftElement.class));
        put("Popover", new AloftBuiltInComponentClass(PopoverAloftElement.class));
        put("Flyout", new AloftBuiltInComponentClass(PopoverAloftElement.class));
        put("Menu", new AloftBuiltInComponentClass(MenuAloftElement.class));
        put("DropdownMenu", new AloftBuiltInComponentClass(MenuAloftElement.class));
        put("ContextMenu", new AloftBuiltInComponentClass(MenuAloftElement.class));
        put("Tooltip", new AloftBuiltInComponentClass(TooltipAloftElement.class));

        // Phase 3 Built-In Composite OS Components
        put("SplitButton", new AloftBuiltInComponentClass(SplitButtonAloftElement.class));
        put("DropDownButton", new AloftBuiltInComponentClass(DropDownButtonAloftElement.class));
        put("AutoSuggestBox", new AloftBuiltInComponentClass(AutoSuggestBoxAloftElement.class));
        put("SearchField", new AloftBuiltInComponentClass(AutoSuggestBoxAloftElement.class));
        put("CommandPalette", new AloftBuiltInComponentClass(AutoSuggestBoxAloftElement.class));
        put("DatePicker", new AloftBuiltInComponentClass(DatePickerAloftElement.class));
        put("TimePicker", new AloftBuiltInComponentClass(DatePickerAloftElement.class));
        put("CalendarDatePicker", new AloftBuiltInComponentClass(DatePickerAloftElement.class));
        put("ColorPicker", new AloftBuiltInComponentClass(ColorPickerAloftElement.class));
        put("Form", new AloftBuiltInComponentClass(FormAloftElement.class));
        put("FieldGroup", new AloftBuiltInComponentClass(FormAloftElement.class));
        put("SettingsGroup", new AloftBuiltInComponentClass(FormAloftElement.class));
        put("AlertDialog", new AloftBuiltInComponentClass(AlertDialogAloftElement.class));
        put("ConfirmDialog", new AloftBuiltInComponentClass(AlertDialogAloftElement.class));
        put("TeachingTip", new AloftBuiltInComponentClass(TeachingTipAloftElement.class));
        put("PopoverTip", new AloftBuiltInComponentClass(TeachingTipAloftElement.class));
        put("HoverCard", new AloftBuiltInComponentClass(HoverCardAloftElement.class));
        put("Toast", new AloftBuiltInComponentClass(ToastAloftElement.class));
        put("Notification", new AloftBuiltInComponentClass(ToastAloftElement.class));
    }

    public void put(String name, AloftComponentClass c) {
        if (name != null && c != null) classes.put(name, c);
    }
    public void register(String name, AloftComponentClass c) { put(name, c); }
    public AloftComponentClass get(String name) { return name == null ? null : classes.get(name); }
    public AloftComponent getComponent(String named) { AloftComponentClass c = get(named); return c == null ? null : c.getComponent(); }
    public boolean exists(String named) { return named != null && classes.containsKey(named); }
    public Set<String> registeredNames() { return Collections.unmodifiableSet(classes.keySet()); }
}
