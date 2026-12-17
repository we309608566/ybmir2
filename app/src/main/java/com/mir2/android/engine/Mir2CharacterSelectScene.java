package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Original ten-anniversary character-selection and create-character scene. */
public final class Mir2CharacterSelectScene {
    public static final int BACKGROUND_FRAME = 65;
    public static final int CREATE_PANEL_FRAME = 73;
    public static final int MAX_CHARACTERS = 2;

    public enum Action { NONE, SELECT_FIRST, SELECT_SECOND, START, CREATE, DELETE, EXIT, CREATE_OK, CREATE_CLOSE, JOB_WARRIOR, JOB_MAGE, JOB_TAOIST, GENDER_MALE, GENDER_FEMALE, DELETE_CONFIRM, DELETE_NO, DELETE_CANCEL }

    private final Mir2MapScene.FrameProvider frames;
    private final List<Mir2MockLoginSession.CharacterInfo> characters = new ArrayList<>();
    private final String serverName;
    private int selected = -1;
    private final boolean[] freezeState = new boolean[MAX_CHARACTERS];
    private final boolean[] unfreezing = new boolean[MAX_CHARACTERS];
    private final boolean[] freezing = new boolean[MAX_CHARACTERS];
    private final int[] transitionFrame = new int[MAX_CHARACTERS];
    private final long[] transitionElapsedMs = new long[MAX_CHARACTERS];
    private int selectedAnimationFrame;
    private long selectedAnimationElapsedMs;
    private int selectedEffectFrame;
    private long selectedEffectElapsedMs;
    private int createPreviewFrame;
    private long createPreviewElapsedMs;
    private boolean createMode;
    private int createSlot;
    private Mir2MockLoginSession.Job createJob = Mir2MockLoginSession.Job.WARRIOR;
    private Mir2MockLoginSession.Gender createGender = Mir2MockLoginSession.Gender.MALE;
    private String createName = "";
    private boolean deleteConfirm;
    private String deleteName = "";
    private Action pressedAction = Action.NONE;
    private int deletePanelWidth = 380, deletePanelHeight = 180;
    private int deleteYesWidth = 96, deleteYesHeight = 34, deleteYesOffsetX, deleteYesOffsetY;
    private int deleteNoWidth = 96, deleteNoHeight = 34, deleteNoOffsetX, deleteNoOffsetY;
    private int deleteCancelWidth = 96, deleteCancelHeight = 34, deleteCancelOffsetX, deleteCancelOffsetY;

    public Mir2CharacterSelectScene(Mir2MapScene.FrameProvider frames, String serverName,
                                    List<Mir2MockLoginSession.CharacterInfo> initialCharacters) {
        if (frames == null || serverName == null || initialCharacters == null) {
            throw new IllegalArgumentException("frames, server name and characters are required");
        }
        if (initialCharacters.size() > MAX_CHARACTERS) throw new IllegalArgumentException("at most two characters are supported");
        this.frames = frames;
        this.serverName = serverName;
        this.characters.addAll(initialCharacters);
        for (int i = 0; i < characters.size(); i++) freezeState[i] = true;
        if (!characters.isEmpty()) {
            selected = 0;
            freezeState[0] = false;
        }
    }

    public List<SceneRenderer.DrawCommand> buildCommands() throws IOException {
        final float scale = CanvasViewport.LOGICAL_WIDTH / 800f;
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();
        WzlWzxLibrary.Frame background = required(Mir2OriginalUiManifest.UI_LIBRARY, BACKGROUND_FRAME);
        commands.add(command(surface -> surface.drawFrameScaled(background, 0, 0, scale, scale)));
        addPressedButtonCommand(commands, scale);
        addCharacterCommands(commands, scale);
        commands.add(command(surface -> {
            float size = 12f * scale;
            float textX = (CanvasViewport.LOGICAL_WIDTH - surface.measureText(serverName, size)) / 2f;
            surface.textOutline(serverName, textX, 8f * scale, size, 0xffffffff, 0xff000000, 1.2f * scale);
        }));
        if (createMode) addCreateCommands(commands, scale);
        if (deleteConfirm) addDeleteCommands(commands, scale);
        return Collections.unmodifiableList(commands);
    }

    private void addPressedButtonCommand(List<SceneRenderer.DrawCommand> commands, float scale) throws IOException {
        int frameIndex;
        float x, y;
        switch (pressedAction) {
            case SELECT_FIRST:
                frameIndex = Mir2OriginalUiManifest.SELECT_FIRST_FRAME; x = 134; y = 454; break;
            case SELECT_SECOND:
                frameIndex = Mir2OriginalUiManifest.SELECT_SECOND_FRAME; x = 685; y = 454; break;
            case START:
                frameIndex = Mir2OriginalUiManifest.SELECT_START_FRAME; x = 385; y = 456; break;
            case CREATE:
                frameIndex = Mir2OriginalUiManifest.SELECT_CREATE_FRAME; x = 348; y = 486; break;
            case DELETE:
                frameIndex = Mir2OriginalUiManifest.SELECT_DELETE_FRAME; x = 347; y = 506; break;
            case EXIT:
                frameIndex = Mir2OriginalUiManifest.SELECT_EXIT_FRAME; x = 379; y = 547; break;
            default:
                return;
        }
        final WzlWzxLibrary.Frame pressed = required(Mir2OriginalUiManifest.UI_LIBRARY, frameIndex);
        final float anchorX = x * scale - pressed.offsetX * scale;
        final float anchorY = y * scale - pressed.offsetY * scale;
        commands.add(command(surface -> surface.drawFrameScaled(pressed, anchorX, anchorY, scale, scale)));
    }

    private void addCharacterCommands(List<SceneRenderer.DrawCommand> commands, float scale) throws IOException {
        for (int i = 0; i < characters.size(); i++) {
            final int slot = i;
            Mir2MockLoginSession.CharacterInfo character = characters.get(i);
            // 10th-anniversary class IDs: warrior=0, mage=1, taoist=2.
            int job = character.job.ordinal();
            // Keep visual placement explicit so UI order changes cannot alter wire/class IDs.
            int layoutJob = displayJobIndex(character.job);
            int gender = character.gender.ordinal();
            int frame;
            float[] position;
            if (unfreezing[slot]) {
                frame = 60 + transitionFrame[slot];
                position = slotPosition(layoutJob, gender, slot);
            } else if (freezing[slot]) {
                frame = 60 + Math.max(0, 12 - transitionFrame[slot]);
                position = slotPosition(layoutJob, gender, slot);
            } else if (freezeState[slot] || slot != selected) {
                frame = 60;
                position = slotPosition(layoutJob, gender, slot);
            } else {
                frame = 40 + selectedAnimationFrame;
                position = standingPosition(layoutJob, gender, slot);
            }
            int frameIndex = frame + job * 40 + gender * 120;
            WzlWzxLibrary.Frame sprite = required(Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY, frameIndex);
            commands.add(command(surface -> surface.drawFrameScaled(
                    sprite, position[0] * scale, position[1] * scale, scale, scale)));
            if (unfreezing[slot] && slot == selected) {
                WzlWzxLibrary.Frame effect = required(Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY,
                        4 + selectedEffectFrame);
                float effectX = (slot == 0 ? 90f : 430f) * scale;
                float effectY = (slot == 0 ? 58f : 60f) * scale;
                commands.add(command(surface -> surface.drawFrameAdditiveScaled(effect,
                        effectX - effect.offsetX * scale, effectY - effect.offsetY * scale,
                        scale, scale)));
            }
            float[] name = slot == 0 ? new float[]{136, 476} : new float[]{586, 476};
            float[] level = slot == 0 ? new float[]{136, 513} : new float[]{666, 513};
            float[] jobNamePosition = slot == 0 ? new float[]{136, 548} : new float[]{638, 548};
            String levelText = Integer.toString(character.level);
            String jobText = jobName(character.job);
            commands.add(command(surface -> surface.textOutline(character.name,
                    name[0] * scale, name[1] * scale, 13f * scale, 0xffffffff,
                    0xff000000, 1.2f * scale)));
            commands.add(command(surface -> surface.textOutline(levelText,
                    level[0] * scale, level[1] * scale, 13f * scale, 0xffffffff,
                    0xff000000, 1.2f * scale)));
            commands.add(command(surface -> surface.textOutline(jobText,
                    jobNamePosition[0] * scale, jobNamePosition[1] * scale, 13f * scale, 0xffffffff,
                    0xff000000, 1.2f * scale)));
        }
    }

    private void addDeleteCommands(List<SceneRenderer.DrawCommand> commands, float scale) throws IOException {
        WzlWzxLibrary.Frame panel = required(Mir2OriginalUiManifest.UI_LIBRARY, 360);
        int yesFrame = pressedAction == Action.DELETE_CONFIRM ? 364 : 363;
        int noFrame = pressedAction == Action.DELETE_NO ? 368 : 367;
        int cancelFrame = pressedAction == Action.DELETE_CANCEL ? 366 : 365;
        WzlWzxLibrary.Frame yes = required(Mir2OriginalUiManifest.UI_LIBRARY, yesFrame);
        WzlWzxLibrary.Frame no = required(Mir2OriginalUiManifest.UI_LIBRARY, noFrame);
        WzlWzxLibrary.Frame cancel = required(Mir2OriginalUiManifest.UI_LIBRARY, cancelFrame);
        float panelLeft = (CanvasViewport.LOGICAL_WIDTH - panel.width * scale) / 2f;
        float panelTop = (CanvasViewport.LOGICAL_HEIGHT - panel.height * scale) / 2f;
        float panelAnchorX = panelLeft - panel.offsetX * scale;
        float panelAnchorY = panelTop - panel.offsetY * scale;
        commands.add(command(surface -> surface.fillRect(0, 0, 640, 480, 0x80000000)));
        commands.add(command(surface -> surface.drawFrameScaled(
                panel, panelAnchorX, panelAnchorY, scale, scale)));
        WzlWzxLibrary.Frame[] buttons = {yes, no, cancel};
        float[] buttonX = {104, 214, 324};
        for (int i = 0; i < buttons.length; i++) {
            final WzlWzxLibrary.Frame button = buttons[i];
            final float x = panelLeft + buttonX[i] * scale;
            final float y = panelTop + 126f * scale;
            commands.add(command(surface -> surface.drawFrameScaled(button, x, y, scale, scale)));
        }
        commands.add(command(surface -> surface.text("确定删除角色 \"" + deleteName + "\"？",
                panelLeft + 39f * scale, panelTop + 38f * scale, 13f * scale, 0xffffffff)));
    }

    private void addCreateCommands(List<SceneRenderer.DrawCommand> commands, float scale) throws IOException {
        final float panelX = (createSlot == 0 ? 87f : 469f) * scale;
        final float panelY = 63f * scale;
        WzlWzxLibrary.Frame panel = required(Mir2OriginalUiManifest.UI_LIBRARY, CREATE_PANEL_FRAME);
        // panelX/panelY are the intended visible top-left for all child controls.
        commands.add(command(surface -> surface.drawFrameScaled(panel,
                panelX - panel.offsetX * scale, panelY - panel.offsetY * scale, scale, scale)));

        int jobIndex = createJob.ordinal();
        int layoutJobIndex = displayJobIndex(createJob);
        int[] jobHighlightFrames = {
                Mir2OriginalUiManifest.CREATE_WARRIOR_HIGHLIGHT_FRAME,
                Mir2OriginalUiManifest.CREATE_MAGE_HIGHLIGHT_FRAME,
                Mir2OriginalUiManifest.CREATE_TAOIST_HIGHLIGHT_FRAME
        };
        float[] jobX = {47, 92, 137};
        WzlWzxLibrary.Frame jobHighlight = required(Mir2OriginalUiManifest.UI_LIBRARY,
                jobHighlightFrames[layoutJobIndex]);
        float jobHighlightX = panelX + jobX[layoutJobIndex] * scale;
        float jobHighlightY = panelY + 156f * scale;
        commands.add(command(surface -> surface.drawFrameScaled(jobHighlight,
                jobHighlightX - jobHighlight.offsetX * scale,
                jobHighlightY - jobHighlight.offsetY * scale, scale, scale)));
        int pressedJobIndex = pressedAction == Action.JOB_WARRIOR ? 0
                : pressedAction == Action.JOB_MAGE ? 1
                : pressedAction == Action.JOB_TAOIST ? 2 : -1;
        if (pressedJobIndex >= 0) {
            int[] jobFrames = {
                    Mir2OriginalUiManifest.CREATE_WARRIOR_FRAME,
                    Mir2OriginalUiManifest.CREATE_MAGE_FRAME,
                    Mir2OriginalUiManifest.CREATE_TAOIST_FRAME
            };
            WzlWzxLibrary.Frame pressedJob = required(Mir2OriginalUiManifest.UI_LIBRARY,
                    jobFrames[pressedJobIndex]);
            float pressedX = panelX + jobX[pressedJobIndex] * scale;
            float pressedY = panelY + 156f * scale;
            commands.add(command(surface -> surface.drawFrameScaled(pressedJob,
                    pressedX - pressedJob.offsetX * scale,
                    pressedY - pressedJob.offsetY * scale, scale, scale)));
        }

        int genderIndex = createGender.ordinal();
        float[] genderX = {92f, 137f};
        int genderHighlightFrame = genderIndex == 0
                ? Mir2OriginalUiManifest.CREATE_MALE_HIGHLIGHT_FRAME
                : Mir2OriginalUiManifest.CREATE_FEMALE_HIGHLIGHT_FRAME;
        WzlWzxLibrary.Frame genderHighlight = required(Mir2OriginalUiManifest.UI_LIBRARY,
                genderHighlightFrame);
        float genderHighlightX = panelX + genderX[genderIndex] * scale;
        float genderHighlightY = panelY + 230f * scale;
        commands.add(command(surface -> surface.drawFrameScaled(genderHighlight,
                genderHighlightX - genderHighlight.offsetX * scale,
                genderHighlightY - genderHighlight.offsetY * scale, scale, scale)));
        int pressedGenderIndex = pressedAction == Action.GENDER_MALE ? 0
                : pressedAction == Action.GENDER_FEMALE ? 1 : -1;
        if (pressedGenderIndex >= 0) {
            int[] genderFrames = {
                    Mir2OriginalUiManifest.CREATE_MALE_FRAME,
                    Mir2OriginalUiManifest.CREATE_FEMALE_FRAME
            };
            WzlWzxLibrary.Frame pressedGender = required(Mir2OriginalUiManifest.UI_LIBRARY,
                    genderFrames[pressedGenderIndex]);
            float pressedX = panelX + genderX[pressedGenderIndex] * scale;
            float pressedY = panelY + 230f * scale;
            commands.add(command(surface -> surface.drawFrameScaled(pressedGender,
                    pressedX - pressedGender.offsetX * scale,
                    pressedY - pressedGender.offsetY * scale, scale, scale)));
        }

        WzlWzxLibrary.Frame agree = required(Mir2OriginalUiManifest.UI_LIBRARY,
                Mir2OriginalUiManifest.CREATE_AGREE_FRAME);
        float agreeX = panelX + 95f * scale;
        float agreeY = panelY + 359f * scale;
        commands.add(command(surface -> surface.drawFrameScaled(agree,
                agreeX - agree.offsetX * scale, agreeY - agree.offsetY * scale, scale, scale)));

        int previewIndex = 40 + jobIndex * 40 + genderIndex * 120 + createPreviewFrame;
        WzlWzxLibrary.Frame preview = required(Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY, previewIndex);
        float[] position = standingPosition(layoutJobIndex, genderIndex, createSlot);
        commands.add(command(surface -> surface.drawFrameScaled(
                preview, position[0] * scale, position[1] * scale, scale, scale)));
    }

    public Action hitAction(float logicalX, float logicalY) throws IOException {
        float x = logicalX / (CanvasViewport.LOGICAL_WIDTH / 800f);
        float y = logicalY / (CanvasViewport.LOGICAL_HEIGHT / 600f);
        if (deleteConfirm) {
            float scale = CanvasViewport.LOGICAL_WIDTH / 800f;
            // Delphi DMessageDlg normal panel; button hit regions are relative to the centered dialog.
            float panelX = (800f - deletePanelWidth) / 2f;
            float panelY = (600f - deletePanelHeight) / 2f;
            if (inside(x, y, panelX + 104 + deleteYesOffsetX, panelY + 126 + deleteYesOffsetY,
                    deleteYesWidth, deleteYesHeight)) return Action.DELETE_CONFIRM;
            if (inside(x, y, panelX + 214 + deleteNoOffsetX, panelY + 126 + deleteNoOffsetY,
                    deleteNoWidth, deleteNoHeight)) return Action.DELETE_NO;
            if (inside(x, y, panelX + 324 + deleteCancelOffsetX, panelY + 126 + deleteCancelOffsetY,
                    deleteCancelWidth, deleteCancelHeight)) return Action.DELETE_CANCEL;
            return Action.NONE;
        }
        if (createMode) {
            float panelX = createSlot == 0 ? 87f : 469f;
            if (inside(x, y, panelX + 246, 63 + 30, 18, 20)) return Action.CREATE_CLOSE;
            if (inside(x, y, panelX + 95, 63 + 359, 90, 29)) return Action.CREATE_OK;
            float[] jobLeft = {47, 92, 137};
            int[] jobFrames = {
                    Mir2OriginalUiManifest.CREATE_WARRIOR_FRAME,
                    Mir2OriginalUiManifest.CREATE_MAGE_FRAME,
                    Mir2OriginalUiManifest.CREATE_TAOIST_FRAME
            };
            Action[] jobActions = {Action.JOB_WARRIOR, Action.JOB_MAGE, Action.JOB_TAOIST};
            for (int i = 0; i < jobLeft.length; i++) {
                WzlWzxLibrary.Frame jobButton = required(Mir2OriginalUiManifest.UI_LIBRARY, jobFrames[i]);
                if (inside(x, y, panelX + jobLeft[i], 63 + 156,
                        jobButton.width, jobButton.height)) return jobActions[i];
            }
            int[] genderFrames = {
                    Mir2OriginalUiManifest.CREATE_MALE_FRAME,
                    Mir2OriginalUiManifest.CREATE_FEMALE_FRAME
            };
            WzlWzxLibrary.Frame maleButton = required(Mir2OriginalUiManifest.UI_LIBRARY, genderFrames[0]);
            WzlWzxLibrary.Frame femaleButton = required(Mir2OriginalUiManifest.UI_LIBRARY, genderFrames[1]);
            if (inside(x, y, panelX + 92, 63 + 230, maleButton.width, maleButton.height)) return Action.GENDER_MALE;
            if (inside(x, y, panelX + 137, 63 + 230, femaleButton.width, femaleButton.height)) return Action.GENDER_FEMALE;
            return Action.NONE;
        }
        if (inside(x, y, 134, 454, 76, 33)) return Action.SELECT_FIRST;
        if (inside(x, y, 685, 454, 76, 33)) return Action.SELECT_SECOND;
        if (inside(x, y, 385, 456, 44, 21)) return Action.START;
        if (inside(x, y, 348, 486, 120, 21)) return Action.CREATE;
        if (inside(x, y, 347, 506, 120, 21)) return Action.DELETE;
        if (inside(x, y, 379, 547, 56, 20)) return Action.EXIT;
        return Action.NONE;
    }

    public void beginCreate() {
        if (characters.size() >= MAX_CHARACTERS) throw new IllegalStateException("最多创建2个角色");
        createSlot = characters.size();
        createMode = true;
        createJob = Mir2MockLoginSession.Job.WARRIOR;
        createGender = Mir2MockLoginSession.Gender.MALE;
        createName = "";
        createPreviewFrame = 0;
        createPreviewElapsedMs = 0;
    }

    public void setCreateName(String name) {
        if (!createMode) throw new IllegalStateException("create panel is not open");
        if (name == null || name.length() > 14) throw new IllegalArgumentException("character name length must be 1..14");
        createName = name;
    }

    public void setCreateJob(Mir2MockLoginSession.Job job) {
        if (!createMode || job == null) throw new IllegalStateException("create panel/job is invalid");
        createJob = job;
    }

    public void setCreateGender(Mir2MockLoginSession.Gender gender) {
        if (!createMode || gender == null) throw new IllegalStateException("create panel/gender is invalid");
        createGender = gender;
    }

    public Mir2MockLoginSession.CharacterInfo confirmCreate() {
        if (!createMode) throw new IllegalStateException("create panel is not open");
        if (createName.trim().isEmpty()) throw new IllegalArgumentException("请输入角色名");
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "select-" + (characters.size() + 1), createName.trim(), createJob, createGender);
        int newSlot = characters.size();
        characters.add(character);
        if (selected < 0) {
            selected = newSlot;
            freezeState[newSlot] = false;
            unfreezing[newSlot] = false;
            freezing[newSlot] = false;
        } else {
            freezeState[newSlot] = true;
            select(newSlot);
        }
        transitionFrame[newSlot] = 0;
        transitionElapsedMs[newSlot] = 0;
        createMode = false;
        return character;
    }

    public void cancelCreate() { createMode = false; }
    public boolean requestDelete() throws IOException {
        if (selected < 0 || selected >= characters.size()) return false;
        WzlWzxLibrary.Frame panel = required(Mir2OriginalUiManifest.UI_LIBRARY, 360);
        WzlWzxLibrary.Frame yes = required(Mir2OriginalUiManifest.UI_LIBRARY, 363);
        WzlWzxLibrary.Frame no = required(Mir2OriginalUiManifest.UI_LIBRARY, 367);
        WzlWzxLibrary.Frame cancel = required(Mir2OriginalUiManifest.UI_LIBRARY, 365);
        deletePanelWidth = panel.width;
        deletePanelHeight = panel.height;
        deleteYesWidth = yes.width;
        deleteYesHeight = yes.height;
        deleteYesOffsetX = yes.offsetX;
        deleteYesOffsetY = yes.offsetY;
        deleteNoWidth = no.width;
        deleteNoHeight = no.height;
        deleteNoOffsetX = no.offsetX;
        deleteNoOffsetY = no.offsetY;
        deleteCancelWidth = cancel.width;
        deleteCancelHeight = cancel.height;
        deleteCancelOffsetX = cancel.offsetX;
        deleteCancelOffsetY = cancel.offsetY;
        deleteName = characters.get(selected).name;
        deleteConfirm = true;
        return true;
    }
    public boolean confirmDelete() {
        if (!deleteConfirm) return false;
        deleteConfirm = false;
        return deleteSelected();
    }
    public void cancelDelete() { deleteConfirm = false; }
    public boolean deleteSelected() {
        if (selected < 0 || selected >= characters.size()) return false;
        int removed = selected;
        characters.remove(removed);
        for (int i = removed; i < characters.size(); i++) {
            freezeState[i] = freezeState[i + 1];
            unfreezing[i] = unfreezing[i + 1];
            freezing[i] = freezing[i + 1];
            transitionFrame[i] = transitionFrame[i + 1];
            transitionElapsedMs[i] = transitionElapsedMs[i + 1];
        }
        int last = characters.size();
        freezeState[last] = false;
        unfreezing[last] = false;
        freezing[last] = false;
        transitionFrame[last] = 0;
        transitionElapsedMs[last] = 0;
        selected = characters.isEmpty() ? -1 : 0;
        selectedAnimationFrame = 0;
        selectedAnimationElapsedMs = 0;
        if (selected >= 0 && freezeState[selected]) {
            unfreezing[selected] = true;
            freezing[selected] = false;
            transitionFrame[selected] = 0;
            transitionElapsedMs[selected] = 0;
        }
        return true;
    }
    public boolean select(int slot) {
        if (slot < 0 || slot >= characters.size()) return false;
        if (selected == slot) return true;
        if (selected >= 0 && selected < characters.size() && !freezeState[selected]) {
            freezing[selected] = true;
            unfreezing[selected] = false;
            transitionFrame[selected] = 0;
            transitionElapsedMs[selected] = 0;
        }
        selected = slot;
        if (freezeState[slot]) {
            unfreezing[slot] = true;
            freezing[slot] = false;
            transitionFrame[slot] = 0;
            transitionElapsedMs[slot] = 0;
        }
        selectedAnimationFrame = 0;
        selectedAnimationElapsedMs = 0;
        return true;
    }

    /** Original selected-character idle action: 16 frames, one frame every 300ms. */
    public void advanceAnimation(long elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("elapsed time cannot be negative");
        if (createMode) {
            AnimationProgress progress = advancePeriodic(
                    createPreviewFrame, createPreviewElapsedMs, elapsedMs, 300L, 16);
            createPreviewFrame = progress.frame;
            createPreviewElapsedMs = progress.remainderMs;
        }
        if (selected >= 0 && selected < characters.size()) {
            AnimationProgress progress = advancePeriodic(
                    selectedEffectFrame, selectedEffectElapsedMs, elapsedMs, 50L, 14);
            selectedEffectFrame = progress.frame;
            selectedEffectElapsedMs = progress.remainderMs;
        }
        for (int slot = 0; slot < characters.size(); slot++) {
            if (unfreezing[slot] || freezing[slot]) {
                long steps = elapsedMs / 50L;
                long remainder = transitionElapsedMs[slot] + elapsedMs % 50L;
                steps += remainder / 50L;
                transitionElapsedMs[slot] = remainder % 50L;
                int remainingFrames = 13 - transitionFrame[slot];
                if (steps >= remainingFrames) {
                    if (unfreezing[slot]) {
                        unfreezing[slot] = false;
                        freezeState[slot] = false;
                    } else {
                        freezing[slot] = false;
                        freezeState[slot] = true;
                    }
                    transitionFrame[slot] = 0;
                    transitionElapsedMs[slot] = 0;
                } else {
                    transitionFrame[slot] += (int) steps;
                }
            } else if (slot == selected && !freezeState[slot]) {
                AnimationProgress progress = advancePeriodic(
                        selectedAnimationFrame, selectedAnimationElapsedMs, elapsedMs, 300L, 16);
                selectedAnimationFrame = progress.frame;
                selectedAnimationElapsedMs = progress.remainderMs;
            }
        }
    }

    private static AnimationProgress advancePeriodic(int frame, long remainderMs,
                                                       long elapsedMs, long intervalMs, int frameCount) {
        long steps = elapsedMs / intervalMs;
        long remainder = remainderMs + elapsedMs % intervalMs;
        steps += remainder / intervalMs;
        remainder %= intervalMs;
        int nextFrame = (frame + (int) (steps % frameCount)) % frameCount;
        return new AnimationProgress(nextFrame, remainder);
    }

    private static final class AnimationProgress {
        final int frame;
        final long remainderMs;
        AnimationProgress(int frame, long remainderMs) {
            this.frame = frame;
            this.remainderMs = remainderMs;
        }
    }

    public void setPressedAction(Action action) {
        if (action == Action.SELECT_FIRST || action == Action.SELECT_SECOND
                || action == Action.START || action == Action.CREATE
                || action == Action.DELETE || action == Action.EXIT
                || action == Action.JOB_WARRIOR || action == Action.JOB_MAGE
                || action == Action.JOB_TAOIST || action == Action.GENDER_MALE
                || action == Action.GENDER_FEMALE || action == Action.DELETE_CONFIRM
                || action == Action.DELETE_NO || action == Action.DELETE_CANCEL) {
            pressedAction = action;
        } else {
            pressedAction = Action.NONE;
        }
    }

    public int selectedAnimationFrame() { return selectedAnimationFrame; }
    public int createPreviewFrame() { return createPreviewFrame; }
    public int selectedIndex() { return selected; }
    public boolean isCreateMode() { return createMode; }
    public String createName() { return createName; }
    public Mir2MockLoginSession.Job createJob() { return createJob; }
    public Mir2MockLoginSession.Gender createGender() { return createGender; }
    public boolean hitCreateNameField(float logicalX, float logicalY) {
        if (!createMode) return false;
        float scale = CanvasViewport.LOGICAL_WIDTH / 800f;
        float panelX = createSlot == 0 ? 87f : 469f;
        return inside(logicalX / scale, logicalY / scale,
                panelX + 62f, 63f + 104f, 128f, 20f);
    }
    public List<Mir2MockLoginSession.CharacterInfo> characters() {
        return Collections.unmodifiableList(new ArrayList<>(characters));
    }

    private WzlWzxLibrary.Frame required(String library, int index) throws IOException {
        WzlWzxLibrary.Frame frame = frames.readFrame(library, index);
        if (frame == null) throw new IOException("original character-select frame missing: " + library + "#" + index);
        return frame;
    }

    private static int displayJobIndex(Mir2MockLoginSession.Job job) {
        if (job == Mir2MockLoginSession.Job.WARRIOR) return 0;
        if (job == Mir2MockLoginSession.Job.MAGE) return 1;
        if (job == Mir2MockLoginSession.Job.TAOIST) return 2;
        throw new IllegalArgumentException("unknown character job");
    }

    private static String jobName(Mir2MockLoginSession.Job job) {
        if (job == Mir2MockLoginSession.Job.MAGE) return "法师";
        if (job == Mir2MockLoginSession.Job.TAOIST) return "道士";
        return "战士";
    }

    private static float[] slotPosition(int job, int gender, int slot) {
        float[][][] positions = {
                {{71, 52}, {65, 55}},
                {{77, 46}, {171, 97}},
                {{85, 63}, {164, 103}}
        };
        float x = positions[job][gender][0];
        float y = positions[job][gender][1];
        if (slot == 1) { x += 340; y += 2; }
        return new float[]{x, y};
    }

    private static float[] standingPosition(int job, int gender, int slot) {
        float[] position = slotPosition(job, gender, slot);
        if (job == 1 && gender == 1) { position[0] -= 30; position[1] -= 14; }
        if (job == 2 && gender == 1) { position[0] -= 23; position[1] -= 20; }
        return position;
    }

    private static boolean inside(float x, float y, float left, float top, float width, float height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private interface DrawAction { void draw(SceneRenderer.DrawSurface surface); }
    private static SceneRenderer.DrawCommand command(DrawAction action) {
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OVERLAY; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) { action.draw(context.surface()); }
        };
    }
}
