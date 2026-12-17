package com.mir2.android;

import android.content.Context;
import android.app.Activity;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.text.InputType;
import android.view.View;
import android.widget.Toast;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;

import com.mir2.android.engine.CanvasViewport;
import com.mir2.android.engine.Mir2AccountDialogScene;
import com.mir2.android.engine.Mir2AssetStore;
import com.mir2.android.engine.Mir2CharacterSelectScene;
import com.mir2.android.engine.Mir2CombatWorld;
import com.mir2.android.engine.Mir2LoginScene;
import com.mir2.android.engine.Mir2MockLoginSession;
import com.mir2.android.engine.Mir2OriginalUiManifest;
import com.mir2.android.engine.Mir2ResourcePaths;
import com.mir2.android.engine.Mir2ResourceCatalog;
import com.mir2.android.engine.Mir2ServerSelectScene;
import com.mir2.android.engine.Mir2TouchZones;
import com.mir2.android.engine.Mir2WorldScene;
import com.mir2.android.engine.Mir2ProtocolMessageIds;
import com.mir2.android.engine.Mir2WorldEventPump;
import com.mir2.android.engine.Mir2SessionCommandExecutor;
import com.mir2.android.engine.SceneRenderer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

/** Direct-start original-asset login canvas. No launcher or diagnostic shell is shown. */
public final class Mir2LoginCanvasView extends View {
    private static final int SOUND_NORMAL_BUTTON = 103;
    private static final int SOUND_ROCK_BUTTON = 104;

    private final CanvasViewport viewport;
    private Mir2AudioEngine audioEngine;
    private final SceneRenderer renderer = new SceneRenderer();
    private AndroidFrameCache frameCache = new AndroidFrameCache(48L * 1024L * 1024L);
    private Mir2AssetStore assets;
    private List<SceneRenderer.DrawCommand> loginCommands = Collections.emptyList();
    private String loadError = "正在检查 /storage/emulated/0/mir2/data 原始素材…";
    private boolean showingServerSelect;
    private int pressedServerIndex = -1;
    private boolean pressedServerClose;
    private int gestureStartServerIndex = -1;
    private boolean gestureStartServerClose;
    private boolean showingCharacterSelect;
    private Mir2CharacterSelectScene characterScene;
    private Mir2CharacterSelectScene.Action pressedCharacterAction = Mir2CharacterSelectScene.Action.NONE;
    private Mir2CharacterSelectScene.Action gestureStartCharacterAction = Mir2CharacterSelectScene.Action.NONE;
    private String selectedServerName;
    private Mir2MockLoginSession session = new Mir2MockLoginSession();
    private Mir2WorldScene worldScene;
    private Mir2WorldEventPump worldEventPump;
    private android.app.AlertDialog merchantDialog;
    private final com.mir2.android.engine.Mir2SnapshotRefreshGate bagSyncGate =
            new com.mir2.android.engine.Mir2SnapshotRefreshGate();
    // Distinguishes a confirmed empty server bag from a snapshot not received yet.
    private volatile boolean serverBagSnapshotReceived;
    private volatile boolean serverEquipmentSnapshotReceived;
    private volatile List<com.mir2.android.engine.Mir2LearnedMagicDecoder.Magic> learnedMagics = Collections.emptyList();
    private final Mir2SessionCommandExecutor sessionCommands = new Mir2SessionCommandExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean sessionCommandPending;
    private boolean movementCommandPending;
    private Mir2CombatWorld savedCombatWorld;
    private boolean savedRunMode;
    private boolean joystickActive;
    private int activeJoystickPointerId = MotionEvent.INVALID_POINTER_ID;
    private int joystickDirection = -1;
    private long lastMovementTick;
    private long lastWorldFrameTime;
    private long lastCharacterFrameTime;
    private Mir2ServerSelectScene serverScene;
    private String loginAccount = Mir2LoginScene.DEFAULT_ACCOUNT;
    private String loginPassword = Mir2LoginScene.DEFAULT_PASSWORD;
    private int focusedLoginField = -1; // 0 account, 1 password
    private Mir2AccountDialogScene.Mode accountDialogMode;
    private String[] registerFields = new String[13];
    private String changeAccount = "";
    private String oldPassword = "";
    private String newPassword = "";
    private String newPasswordConfirmation = "";
    private int focusedAccountField = -1;
    private Mir2AccountDialogScene.Action pressedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
    private Mir2AccountDialogScene.Action gestureStartAccountDialogAction = Mir2AccountDialogScene.Action.NONE;

    public Mir2LoginCanvasView(Context context) {
        super(context);
        viewport = new CanvasViewport(1, 1, getResources().getDisplayMetrics().density);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setFocusable(true);
        setFocusableInTouchMode(true);
        reloadResources();
    }

    private Mir2ServerSelectScene createServerSelectScene() {
        List<Mir2ServerSelectScene.Server> choices = new ArrayList<>();
        if (session != null) {
            for (Mir2MockLoginSession.Server server : session.servers()) {
                choices.add(new Mir2ServerSelectScene.Server(server.name, server.status));
            }
        }
        return new Mir2ServerSelectScene(assets::readFrame, choices);
    }

    /** Installs the local mock or a configured remote protocol session before login begins. */
    public synchronized void setSession(Mir2MockLoginSession newSession) {
        if (newSession == null) throw new IllegalArgumentException("session is required");
        if (worldScene != null) throw new IllegalStateException("cannot replace a session while in the world");
        stopWorldEventPump();
        if (session != null) session.close();
        session = newSession;
        learnedMagics = Collections.emptyList();
        selectedServerName = null;
        showingServerSelect = false;
        showingCharacterSelect = false;
        if (assets != null) serverScene = createServerSelectScene();
        invalidate();
    }

    public synchronized void closeSession() {
        stopWorldEventPump();
        sessionCommands.close();
        final Mir2MockLoginSession closingSession = session;
        if (closingSession != null) {
            // Socket teardown can wait behind an in-flight synchronized TCP
            // exchange. Activity destruction must not wait on that network I/O.
            Thread cleanup = new Thread(closingSession::close, "mir2-session-close");
            cleanup.setDaemon(true);
            cleanup.start();
        }
    }

    /**
     * Runs blocking gate operations off the UI thread and returns their result
     * to the view thread. The session executor serializes operations because a
     * MIR2 gate connection is an ordered request/response stream.
     */
    private <T> void executeSessionCommand(Callable<T> command,
                                           Mir2SessionCommandExecutor.Callback<T> callback) {
        if (sessionCommandPending || sessionCommands.isClosed()) return;
        sessionCommandPending = true;
        invalidate();
        try {
            sessionCommands.submit(command, mainHandler::post, (value, failure) -> {
                sessionCommandPending = false;
                callback.onComplete(value, failure);
                invalidate();
            });
        } catch (RuntimeException rejected) {
            sessionCommandPending = false;
            Toast.makeText(getContext(), "操作未能提交：" + rejected.getMessage(),
                    Toast.LENGTH_SHORT).show();
            invalidate();
        }
    }
    private void executeMovementCommand(final Mir2WorldScene scene, final int direction) {
        if (movementCommandPending || sessionCommands.isClosed()) return;
        movementCommandPending = true;
        try {
            sessionCommands.submit(() -> scene.move(direction, session), mainHandler::post,
                    (moved, failure) -> {
                        movementCommandPending = false;
                        // The view may have detached while the blocking request was
                        // in flight. Never apply an old scene's result to a replacement scene.
                        if (worldScene == scene) {
                            if (failure != null) {
                                loadError = "比奇地图通信失败：" + failure.getMessage();
                            } else if (Boolean.TRUE.equals(moved)) {
                                int footstepSound = scene.consumeFootstepSoundIndex();
                                if (footstepSound >= 0) playOriginalSound(footstepSound);
                            }
                        }
                        invalidate();
                    });
        } catch (RuntimeException rejected) {
            movementCommandPending = false;
            loadError = "移动命令无法提交：" + rejected.getMessage();
            invalidate();
        }
    }

    /** Applies only world-actor records whose packed layouts are confirmed by the Delphi client. */
    private void applyServerWorldEvent(com.mir2.android.engine.Mir2SessionResponse event)
            throws IOException {
        if (worldScene == null || event == null) return;
        if (event.ident == Mir2ProtocolMessageIds.SM_CLEAR_OBJECTS) {
            worldScene.clearServerActors();
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SHOW_EVENT) {
            byte[] body = event.body.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
            if (body.length < 4) {
                throw new IOException("SM_SHOWEVENT requires a 4-byte TShortMessage body");
            }
            int eventParameter = java.nio.ByteBuffer.wrap(body)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN).getShort() & 0xffff;
            worldScene.showServerMapEvent(event.recog, event.tag & 0xffff,
                    event.series, event.param, eventParameter);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_HIDE_EVENT) {
            worldScene.hideServerMapEvent(event.recog);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SEND_USE_ITEMS) {
            java.util.List<com.mir2.android.engine.Mir2BagItemsDecoder.Item> equipment =
                    com.mir2.android.engine.Mir2UseItemsDecoder.decode(event);
            worldScene.updateServerEquippedItems(equipment);
            serverEquipmentSnapshotReceived = true;
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_STD_ITEMS) {
            java.util.Map<Integer, com.mir2.android.engine.Mir2StandardItemDecoder.ItemDef> definitions =
                    com.mir2.android.engine.Mir2StandardItemDecoder.decode(event);
            // Item actions use serverItemDefs while legacy name rendering reads
            // serverStandardItems. Both are views of this same authoritative table.
            worldScene.updateServerStandardItems(definitions);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_OPEN_DOOR_OK) {
            worldScene.updateServerDoor(event.param, event.tag, true);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_CLOSE_DOOR) {
            worldScene.updateServerDoor(event.param, event.tag, false);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_OPEN_DOOR_LOCK) {
            worldScene.markPendingDoorLocked();
            post(() -> Toast.makeText(getContext(), "门已上锁", Toast.LENGTH_SHORT).show());
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_WIN_EXP) {
            worldScene.updateServerExperience(event.recog);
            if (event.param > 0) {
                post(() -> Toast.makeText(getContext(), "获得经验 +" + event.param,
                        Toast.LENGTH_SHORT).show());
            }
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_LEVEL_UP) {
            worldScene.updateServerLevelUp(event.recog, event.param);
            post(() -> Toast.makeText(getContext(), "升级成功，当前等级 " + event.param,
                    Toast.LENGTH_LONG).show());
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SUB_ABILITY) {
            worldScene.updateServerSubAbility(event.recog, event.param, event.tag, event.series);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_WEIGHT_CHANGED) {
            worldScene.updateServerWeight(event.recog, event.param, event.tag);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_GOLD_CHANGED) {
            int previousGold = worldScene.updateServerGold(event.recog);
            int delta = event.recog - previousGold;
            if (delta != 0) {
                Toast.makeText(getContext(), (delta > 0 ? "+" : "") + delta + " 金币",
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_BAG_ITEMS) {
            java.util.List<com.mir2.android.engine.Mir2BagItemsDecoder.Item> items =
                    com.mir2.android.engine.Mir2BagItemsDecoder.decode(event);
            worldScene.updateServerBagItems(items);
            serverBagSnapshotReceived = true;
            // Clear only inventory-sync errors; keep unrelated scene/session errors visible.
            if (loadError != null && loadError.startsWith("背包同步")) loadError = null;
            if (bagSyncGate.complete()) requestRemoteBagSync();
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SEND_GOODS_LIST) {
            java.util.List<com.mir2.android.engine.Mir2MerchantGoodsDecoder.Good> goods =
                    com.mir2.android.engine.Mir2MerchantGoodsDecoder.decode(event.body);
            worldScene.updateServerMerchantGoods(event.recog, goods);
            post(() -> showMerchantGoodsDialog(event.recog, goods));
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SEND_DETAIL_GOODS_LIST) {
            java.util.List<com.mir2.android.engine.Mir2MerchantDetailGoodsDecoder.Good> goods =
                    com.mir2.android.engine.Mir2MerchantDetailGoodsDecoder.decode(event.body);
            worldScene.updateServerMerchantDetailGoods(event.recog, event.tag, goods);
            post(() -> showMerchantDetailGoodsDialog(event.recog, goods));
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SEND_USER_SELL) {
            post(() -> showMerchantBagSelectionDialog(false));
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SEND_USER_REPAIR) {
            post(() -> showMerchantBagSelectionDialog(true));
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_BUY_ITEM_SUCCESS
                || event.ident == Mir2ProtocolMessageIds.SM_USER_SELL_ITEM_OK
                || event.ident == Mir2ProtocolMessageIds.SM_USER_REPAIR_ITEM_OK) {
            requestRemoteBagSync();
            post(() -> Toast.makeText(getContext(), "商人物品操作已由服务器确认",
                    Toast.LENGTH_SHORT).show());
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_BUY_ITEM_FAIL
                || event.ident == Mir2ProtocolMessageIds.SM_USER_SELL_ITEM_FAIL
                || event.ident == Mir2ProtocolMessageIds.SM_USER_REPAIR_ITEM_FAIL) {
            post(() -> Toast.makeText(getContext(), "商人物品操作未获服务器确认，错误码：" + event.recog,
                    Toast.LENGTH_LONG).show());
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SEND_BUY_PRICE
                || event.ident == Mir2ProtocolMessageIds.SM_SEND_REPAIR_COST) {
            post(() -> Toast.makeText(getContext(), event.recog < 0
                    ? "价格暂不可用" : "价格：" + event.recog + " 金币", Toast.LENGTH_SHORT).show());
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_ADD_ITEM
                || event.ident == Mir2ProtocolMessageIds.SM_DEL_ITEM
                || event.ident == Mir2ProtocolMessageIds.SM_UPDATE_ITEM
                || event.ident == Mir2ProtocolMessageIds.SM_DEL_ITEMS) {
            requestRemoteBagSync();
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_MERCHANT_SAY) {
            final com.mir2.android.engine.Mir2MerchantDialog dialog =
                    com.mir2.android.engine.Mir2MerchantDialog.decode(event.recog, event.body);
            post(() -> showMerchantDialog(dialog));
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_MERCHANT_DIALOG_CLOSE) {
            post(() -> {
                if (merchantDialog != null) {
                    merchantDialog.dismiss();
                    merchantDialog = null;
                }
            });
            return;
        }
        final int actorId = event.recog;
        if (event.ident == Mir2ProtocolMessageIds.SM_MAGIC_FIRE) {
            worldScene.enqueueServerMagicFire(
                    com.mir2.android.engine.Mir2MagicFireEventDecoder.decode(event));
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_MAGIC_FIRE_FAIL) {
            worldScene.clearServerMagicFireEventsForCaster(actorId);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_SPELL) {
            if (actorId == session.worldActorId()) {
                worldScene.beginSpell();
            } else {
                com.mir2.android.engine.Mir2CombatWorld.RemoteHuman caster =
                        worldScene.combatWorld().remoteHuman(actorId);
                if (caster != null) {
                    com.mir2.android.engine.Mir2PlayerController controller = caster.controller();
                    worldScene.upsertServerHuman(actorId, controller.tileX(), controller.tileY(),
                            controller.direction(), caster.feature(),
                            com.mir2.android.engine.Mir2PlayerController.Motion.SPELL);
                }
            }
            return;
        }
        if (actorId == session.worldActorId()) {
            if (event.ident == Mir2ProtocolMessageIds.SM_MOVE_FAIL) {
                worldScene.applyServerMoveFail(event.param, event.tag, event.series);
            } else if (event.ident == Mir2ProtocolMessageIds.SM_ALIVE) {
                worldScene.applyServerPlayerAlive(event.param, event.tag);
            } else if (event.ident == Mir2ProtocolMessageIds.SM_STRUCK) {
                worldScene.applyServerPlayerStruck(event.param, event.tag);
            } else if (event.ident == Mir2ProtocolMessageIds.SM_DEATH
                    || event.ident == Mir2ProtocolMessageIds.SM_NOW_DEATH) {
                worldScene.applyServerPlayerDeath();
            }
            // Delphi ClMain deliberately ignores SM_HIT-family echoes for g_MySelf:
            // the local attack animation already began when CM_HIT was sent.
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_HIDE
                || event.ident == Mir2ProtocolMessageIds.SM_DISAPPEAR
                || event.ident == Mir2ProtocolMessageIds.SM_GHOST
                || event.ident == Mir2ProtocolMessageIds.SM_SPACE_MOVE_HIDE
                || event.ident == Mir2ProtocolMessageIds.SM_SPACE_MOVE_HIDE_2) {
            worldScene.removeServerMonster(actorId);
            worldScene.removeServerHuman(actorId);
            worldScene.removeServerNpc(actorId);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_USERNAME) {
            String name = event.body == null ? "" : event.body.trim();
            int separator = name.indexOf('\\');
            if (separator >= 0) name = name.substring(0, separator);
            worldScene.renameServerMonster(actorId, name);
            worldScene.renameServerHuman(actorId, name);
            worldScene.renameServerNpc(actorId, name);
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_FEATURE_CHANGED) {
            int feature = (event.param & 0xffff) | ((event.tag & 0xffff) << 16);
            int newRace = feature & 0xff;
            com.mir2.android.engine.Mir2CombatWorld.Actor monster =
                    worldScene.combatWorld().monster(actorId);
            com.mir2.android.engine.Mir2CombatWorld.RemoteHuman human =
                    worldScene.combatWorld().remoteHuman(actorId);
            com.mir2.android.engine.Mir2CombatWorld.Npc npc =
                    worldScene.combatWorld().npc(actorId);
            if (newRace == 0) {
                if (monster != null) {
                    worldScene.removeServerMonster(actorId);
                    worldScene.upsertServerHuman(actorId, monster.tileX, monster.tileY,
                            monster.direction, feature,
                            com.mir2.android.engine.Mir2PlayerController.Motion.STAND);
                } else if (npc != null) {
                    worldScene.removeServerNpc(actorId);
                    worldScene.upsertServerHuman(actorId, npc.tileX, npc.tileY,
                            npc.direction, feature,
                            com.mir2.android.engine.Mir2PlayerController.Motion.STAND);
                } else {
                    worldScene.updateServerHumanFeature(actorId, feature);
                }
            } else if (com.mir2.android.engine.Mir2CombatWorld.isNpcRace(newRace)) {
                if (monster != null) {
                    worldScene.removeServerMonster(actorId);
                    worldScene.upsertServerNpc(actorId, monster.tileX, monster.tileY,
                            monster.direction, (feature >>> 16) & 0xffff);
                } else if (human != null) {
                    com.mir2.android.engine.Mir2PlayerController controller = human.controller();
                    worldScene.removeServerHuman(actorId);
                    worldScene.upsertServerNpc(actorId, controller.tileX(), controller.tileY(),
                            controller.direction(), (feature >>> 16) & 0xffff);
                } else {
                    worldScene.updateServerNpcAppearance(actorId, feature);
                }
            } else {
                if (npc != null) {
                    worldScene.removeServerNpc(actorId);
                    worldScene.upsertServerMonster(actorId, npc.tileX, npc.tileY,
                            npc.direction, feature,
                            com.mir2.android.engine.Mir2MonsterSpriteResolver.Action.STAND);
                } else if (human != null) {
                    com.mir2.android.engine.Mir2PlayerController controller = human.controller();
                    worldScene.removeServerHuman(actorId);
                    worldScene.upsertServerMonster(actorId, controller.tileX(), controller.tileY(),
                            controller.direction(), feature,
                            com.mir2.android.engine.Mir2MonsterSpriteResolver.Action.STAND);
                } else {
                    worldScene.updateServerMonsterFeature(actorId, feature);
                }
            }
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_HEALTH_SPELL_CHANGED) {
            if (!worldScene.updateServerHumanVitals(actorId, event.param, event.series)
                    && !worldScene.updateServerMonsterVitals(actorId, event.param, event.series)) {
                worldScene.updateServerNpcVitals(actorId, event.param, event.series);
            }
            return;
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_STRUCK) {
            com.mir2.android.engine.Mir2StruckEventDecoder.Update struck =
                    com.mir2.android.engine.Mir2StruckEventDecoder.decode(event);
            worldScene.applyServerMonsterStruck(struck);
            com.mir2.android.engine.Mir2CombatWorld.RemoteHuman human =
                    worldScene.combatWorld().remoteHuman(actorId);
            if (human != null) {
                worldScene.updateServerHumanVitals(actorId, struck.hp, struck.maxHp);
            } else {
                worldScene.updateServerNpcVitals(actorId, struck.hp, struck.maxHp);
            }
            if (human != null) {
                com.mir2.android.engine.Mir2PlayerController controller = human.controller();
                worldScene.updateServerHumanFeature(actorId, struck.feature);
                worldScene.upsertServerHuman(actorId, controller.tileX(), controller.tileY(),
                        controller.direction(), struck.feature,
                        com.mir2.android.engine.Mir2PlayerController.Motion.STRUCK);
            }
            return;
        }
        if (Mir2ProtocolMessageIds.isActorAttackAction(event.ident)) {
            worldScene.updateServerMonsterAction(actorId, event.series & 0xff,
                    com.mir2.android.engine.Mir2MonsterSpriteResolver.Action.ATTACK);
            com.mir2.android.engine.Mir2CombatWorld.RemoteHuman human =
                    worldScene.combatWorld().remoteHuman(actorId);
            if (human != null) {
                com.mir2.android.engine.Mir2PlayerController controller = human.controller();
                com.mir2.android.engine.Mir2PlayerController.Motion humanAttack =
                        event.ident == Mir2ProtocolMessageIds.SM_BIG_HIT
                                ? com.mir2.android.engine.Mir2PlayerController.Motion.BIG_HIT
                                : event.ident == Mir2ProtocolMessageIds.SM_HEAVY_HIT
                                ? com.mir2.android.engine.Mir2PlayerController.Motion.HEAVY_HIT
                                : com.mir2.android.engine.Mir2PlayerController.Motion.ATTACK;
                worldScene.upsertServerHuman(actorId, controller.tileX(), controller.tileY(),
                        event.series & 0xff, human.feature(), humanAttack);
            }
            return;
        }
        com.mir2.android.engine.Mir2DelphiActorEventDecoder.ActorUpdate update =
                com.mir2.android.engine.Mir2DelphiActorEventDecoder.decode(event);
        if (update == null) return;
        String actorName = decodeActorNameSuffix(event.body);
        if (!actorName.isEmpty()) {
            worldScene.renameServerMonster(actorId, actorName);
            worldScene.renameServerHuman(actorId, actorName);
            worldScene.renameServerNpc(actorId, actorName);
        }
        if (event.ident == Mir2ProtocolMessageIds.SM_ALIVE
                || event.ident == Mir2ProtocolMessageIds.SM_SKELETON) {
            com.mir2.android.engine.Mir2CombatWorld.Actor existing =
                    worldScene.combatWorld().monster(actorId);
            if (existing != null) {
                // Delphi uses Series for damage on these messages, not direction.
                worldScene.updateServerMonsterAction(actorId, existing.direction, update.action);
                if (event.tag > 0 && event.param >= 0 && event.param <= event.tag) {
                    worldScene.updateServerMonsterVitals(actorId, event.param, event.tag);
                }
            }
            com.mir2.android.engine.Mir2CombatWorld.RemoteHuman human =
                    worldScene.combatWorld().remoteHuman(actorId);
            if (human != null) {
                if (event.ident == Mir2ProtocolMessageIds.SM_SKELETON) {
                    worldScene.removeServerHuman(actorId);
                } else {
                    if (event.tag > 0 && event.param >= 0 && event.param <= event.tag) {
                        worldScene.updateServerHumanVitals(actorId, event.param, event.tag);
                    }
                    com.mir2.android.engine.Mir2PlayerController controller = human.controller();
                    worldScene.upsertServerHuman(actorId, controller.tileX(), controller.tileY(),
                            controller.direction(), human.feature(),
                            com.mir2.android.engine.Mir2PlayerController.Motion.STAND);
                }
            }
            com.mir2.android.engine.Mir2CombatWorld.Npc npc =
                    worldScene.combatWorld().npc(actorId);
            if (npc != null && event.ident == Mir2ProtocolMessageIds.SM_ALIVE) {
                // SM_ALIVE stores HP/maxHP in Param/Tag; retain the NPC's known map tile.
                if (event.tag > 0 && event.param >= 0 && event.param <= event.tag) {
                    worldScene.updateServerNpcVitals(actorId, event.param, event.tag);
                }
                worldScene.upsertServerNpc(actorId, npc.tileX, npc.tileY,
                        npc.direction, update.appearance);
            }
            return;
        }
        if (update.isNpc()) {
            worldScene.removeServerMonster(actorId);
            worldScene.removeServerHuman(actorId);
            worldScene.upsertServerNpc(update.id, update.tileX, update.tileY,
                    update.direction, update.appearance);
            return;
        }
        if (update.isHuman()) {
            worldScene.removeServerMonster(actorId);
            worldScene.removeServerNpc(actorId);
            com.mir2.android.engine.Mir2PlayerController.Motion motion;
            if (update.action == com.mir2.android.engine.Mir2MonsterSpriteResolver.Action.WALK) {
                motion = (event.ident == Mir2ProtocolMessageIds.SM_RUN
                        || event.ident == Mir2ProtocolMessageIds.SM_HORSE_RUN)
                        ? com.mir2.android.engine.Mir2PlayerController.Motion.RUN
                        : com.mir2.android.engine.Mir2PlayerController.Motion.WALK;
            } else if (update.action == com.mir2.android.engine.Mir2MonsterSpriteResolver.Action.DIE
                    || update.action == com.mir2.android.engine.Mir2MonsterSpriteResolver.Action.DEATH) {
                com.mir2.android.engine.Mir2CombatWorld.RemoteHuman existing =
                        worldScene.combatWorld().remoteHuman(actorId);
                int facing = existing == null ? 4 : existing.controller().direction();
                // Keep the actor at the authoritative death tile until SM_SKELETON/SM_HIDE.
                worldScene.upsertServerHuman(actorId, update.tileX, update.tileY,
                        facing, update.feature,
                        com.mir2.android.engine.Mir2PlayerController.Motion.DIE);
                return;
            } else if (event.ident == Mir2ProtocolMessageIds.SM_SIT_DOWN) {
                motion = com.mir2.android.engine.Mir2PlayerController.Motion.SIT_DOWN;
            } else {
                motion = com.mir2.android.engine.Mir2PlayerController.Motion.STAND;
            }
            worldScene.upsertServerHuman(update.id, update.tileX, update.tileY,
                    update.direction, update.feature, motion);
            return;
        }
        worldScene.removeServerHuman(actorId);
        worldScene.removeServerNpc(actorId);
        int actorDirection = update.direction;
        if (event.ident == Mir2ProtocolMessageIds.SM_DEATH
                || event.ident == Mir2ProtocolMessageIds.SM_NOW_DEATH) {
            com.mir2.android.engine.Mir2CombatWorld.Actor existing =
                    worldScene.combatWorld().monster(actorId);
            actorDirection = existing == null ? 4 : existing.direction;
        }
        worldScene.upsertServerMonster(update.id, update.tileX, update.tileY,
                actorDirection, update.feature, update.action);
        if (event.ident == Mir2ProtocolMessageIds.SM_DEATH
                || event.ident == Mir2ProtocolMessageIds.SM_NOW_DEATH) {
            com.mir2.android.engine.Mir2CombatWorld.Actor actor =
                    worldScene.combatWorld().monster(actorId);
            if (actor != null) {
                worldScene.updateServerMonsterVitals(actorId, 0, Math.max(1, actor.maxHp));
            }
        }
    }

    private static String decodeActorNameSuffix(String body) {
        if (body == null || body.length() <= 8) return "";
        String suffix = body.substring(8).trim();
        int slash = suffix.indexOf('/');
        if (slash >= 0) suffix = suffix.substring(slash + 1);
        int backslash = suffix.indexOf('\\');
        if (backslash >= 0) suffix = suffix.substring(0, backslash);
        return suffix.trim();
    }

    /** Starts the bounded RunGate receiver only for a real TCP world session. */
    /** Shows Delphi tagged merchant links and forwards the selected server tag unchanged. */
    /** Coalesces inventory refresh requests while a server snapshot is outstanding. */
    private void requestRemoteBagSync() {
        if (session == null || !session.hasRemoteWorldEventStream()
                || sessionCommands.isClosed()) return;
        long now = SystemClock.uptimeMillis();
        if (bagSyncGate.expire(now, 10000L)) {
            loadError = "背包同步响应超时，请重新打开背包重试";
        }
        if (!bagSyncGate.begin(now)) return;
        mainHandler.postDelayed(() -> {
            if (bagSyncGate.expire(SystemClock.uptimeMillis(), 30000L)) {
                loadError = "背包同步响应超时，请重新打开背包重试";
                invalidate();
            }
        }, 30000L);
        // Queue this refresh even while another command is active. The single
        // worker preserves wire order; executeSessionCommand intentionally
        // rejects concurrent UI actions and must not be used for sync traffic.
        try {
            sessionCommands.submit(() -> {
                session.queryBagItems();
                return Boolean.TRUE;
            }, mainHandler::post, (sent, failure) -> {
                if (failure != null) {
                    loadError = "背包同步请求失败：" + failure.getMessage();
                    invalidate();
                    if (bagSyncGate.fail()) requestRemoteBagSync();
                }
            });
        } catch (RuntimeException rejected) {
            loadError = "背包同步请求未能排队：" + rejected.getMessage();
            invalidate();
            if (bagSyncGate.fail()) requestRemoteBagSync();
        }
    }

    private void submitTakeOnItem(int makeIndex, int slot) {
        executeSessionCommand(() -> {
            session.takeOnItem(makeIndex, slot);
            return Boolean.TRUE;
        }, (sent, failure) -> {
            if (failure != null) {
                loadError = "装备物品失败：" + failure.getMessage();
            } else {
                Toast.makeText(getContext(), "已提交装备请求", Toast.LENGTH_SHORT).show();
                requestRemoteBagSync();
            }
            invalidate();
        });
    }

    private void showWorldBagDialog() {
        final Mir2WorldScene scene = worldScene;
        if (scene == null) return;
        try {
            if (session.hasRemoteWorldEventStream()) {
                List<com.mir2.android.engine.Mir2BagItemsDecoder.Item> items =
                        scene.combatWorld().serverBagItems();
                if (items.isEmpty() && !serverBagSnapshotReceived) {
                    requestRemoteBagSync();
                    Toast.makeText(getContext(), "正在同步服务器背包", Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] labels = new String[items.size() + 1];
                labels[0] = "丢弃金币";
                for (int i = 0; i < items.size(); i++) {
                    com.mir2.android.engine.Mir2BagItemsDecoder.Item item = items.get(i);
                    com.mir2.android.engine.Mir2StandardItemDecoder.ItemDef definition =
                            scene.combatWorld().serverItemDefinition(item.itemIndex);
                    String name = definition == null || definition.name.isEmpty()
                            ? "物品 #" + item.itemIndex : definition.name;
                    labels[i + 1] = name + "  " + item.durability + "/" + item.maxDurability;
                }
                int currentGold = scene.combatWorld().player().gold;
                merchantDialog = new android.app.AlertDialog.Builder(getContext())
                        .setTitle("背包  金币：" + currentGold)
                        .setItems(labels, (dialog, which) -> {
                            if (which == 0) {
                                showDropGoldDialog();
                                return;
                            }
                            int itemIndex = which - 1;
                            if (itemIndex < 0 || itemIndex >= items.size()) return;
                            com.mir2.android.engine.Mir2BagItemsDecoder.Item item = items.get(itemIndex);
                            String name;
                            int stdMode;
                            try {
                                com.mir2.android.engine.Mir2StandardItemDecoder.ItemDef definition =
                                        scene.combatWorld().serverItemDefinition(item.itemIndex);
                                name = definition == null ? "物品 #" + item.itemIndex : definition.name;
                                stdMode = definition == null ? -1 : definition.stdMode;
                            } catch (IOException | RuntimeException error) {
                                loadError = "读取物品定义失败：" + error.getMessage();
                                invalidate();
                                return;
                            }
                            android.app.AlertDialog.Builder details =
                                    new android.app.AlertDialog.Builder(getContext())
                                            .setTitle(name)
                                            .setMessage("耐久：" + item.durability + "/" + item.maxDurability
                                                    + "\nMakeIndex：" + item.makeIndex);
                            int[] equipSlots =
                                    com.mir2.android.engine.Mir2EquipmentSlotResolver.slotsFor(stdMode);
                            if (equipSlots.length > 0) {
                                details.setPositiveButton("装备", (ignored, result) -> {
                                    if (equipSlots.length == 1) {
                                        submitTakeOnItem(item.makeIndex, equipSlots[0]);
                                    } else {
                                        new android.app.AlertDialog.Builder(getContext())
                                                .setTitle("选择装备位置")
                                                .setItems(new String[]{"左侧", "右侧"}, (choice, selected) ->
                                                        submitTakeOnItem(item.makeIndex, equipSlots[selected]))
                                                .setNegativeButton("取消", null)
                                                .show();
                                    }
                                });
                            } else if (stdMode >= 0 && (stdMode <= 4 || stdMode == 31)) {
                                details.setPositiveButton("使用", (ignored, result) ->
                                        executeSessionCommand(() -> {
                                            session.useItem(item.makeIndex);
                                            return Boolean.TRUE;
                                        }, (sent, failure) -> {
                                            if (failure != null) {
                                                loadError = "使用物品失败：" + failure.getMessage();
                                            } else {
                                                Toast.makeText(getContext(), "已提交使用物品请求",
                                                        Toast.LENGTH_SHORT).show();
                                                requestRemoteBagSync();
                                            }
                                            invalidate();
                                        }));
                            } else {
                                details.setPositiveButton("关闭", null);
                            }
                            details.setNeutralButton("丢弃", (ignored, result) ->
                                    new android.app.AlertDialog.Builder(getContext())
                                            .setMessage("确认丢弃 1 个 " + name + "？")
                                            .setPositiveButton("丢弃", (confirm, selected) ->
                                                    executeSessionCommand(() -> {
                                                        session.dropItem(item.makeIndex, 1);
                                                        return Boolean.TRUE;
                                                    }, (sent, failure) -> {
                                                        if (failure != null) {
                                                            loadError = "丢弃物品失败：" + failure.getMessage();
                                                        } else {
                                                            Toast.makeText(getContext(), "已提交丢弃请求",
                                                                    Toast.LENGTH_SHORT).show();
                                                            requestRemoteBagSync();
                                                        }
                                                        invalidate();
                                                    }))
                                            .setNegativeButton("取消", null)
                                            .show());
                            details.setNegativeButton("返回", null).show();
                        })
                        .setNeutralButton("装备栏", (dialog, which) -> showEquipmentDialog())
                        .setNegativeButton("关闭", null)
                        .create();
            } else {
                List<com.mir2.android.engine.Mir2CombatWorld.InventoryStack> stacks =
                        scene.combatWorld().inventory();
                String[] labels = new String[stacks.size()];
                for (int i = 0; i < stacks.size(); i++) {
                    com.mir2.android.engine.Mir2CombatWorld.InventoryStack stack = stacks.get(i);
                    labels[i] = stack.name + " ×" + stack.count;
                }
                merchantDialog = new android.app.AlertDialog.Builder(getContext())
                        .setTitle("背包")
                        .setItems(labels, (dialog, which) -> { })
                        .setNegativeButton("关闭", null)
                        .create();
            }
            merchantDialog.setOnDismissListener(ignored -> merchantDialog = null);
            merchantDialog.show();
        } catch (IOException | RuntimeException error) {
            loadError = "打开背包失败：" + error.getMessage();
            invalidate();
        }
    }

    private void showDropGoldDialog() {
        android.widget.EditText amount = new android.widget.EditText(getContext());
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        amount.setText("1");
        new android.app.AlertDialog.Builder(getContext())
                .setTitle("丢弃金币")
                .setMessage("请输入要丢弃的金币数量")
                .setView(amount)
                .setPositiveButton("丢弃", (dialog, which) -> {
                    int value;
                    try {
                        value = Integer.parseInt(amount.getText().toString().trim());
                    } catch (NumberFormatException error) {
                        Toast.makeText(getContext(), "金币数量无效", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (value <= 0) {
                        Toast.makeText(getContext(), "金币数量必须大于 0", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    executeSessionCommand(() -> {
                        session.dropGold(value);
                        return Boolean.TRUE;
                    }, (sent, failure) -> {
                        if (failure != null) {
                            loadError = "丢弃金币失败：" + failure.getMessage();
                        } else {
                            Toast.makeText(getContext(), "已提交丢弃金币请求",
                                    Toast.LENGTH_SHORT).show();
                        }
                        invalidate();
                    });
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showEquipmentDialog() {
        if (merchantDialog != null) {
            merchantDialog.dismiss();
            merchantDialog = null;
        }
        final Mir2WorldScene scene = worldScene;
        if (scene == null) return;
        try {
            List<com.mir2.android.engine.Mir2BagItemsDecoder.Item> items =
                    scene.combatWorld().serverEquippedItems();
            if (items.isEmpty()) {
                if (serverEquipmentSnapshotReceived) {
                    merchantDialog = new android.app.AlertDialog.Builder(getContext())
                            .setTitle("已装备物品")
                            .setMessage("当前没有已装备物品")
                            .setPositiveButton("关闭", null)
                            .create();
                    merchantDialog.setOnDismissListener(ignored -> merchantDialog = null);
                    merchantDialog.show();
                } else {
                    Toast.makeText(getContext(), "装备数据尚未同步", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            String[] labels = new String[items.size()];
            for (int i = 0; i < items.size(); i++) {
                com.mir2.android.engine.Mir2BagItemsDecoder.Item item = items.get(i);
                com.mir2.android.engine.Mir2StandardItemDecoder.ItemDef definition =
                        scene.combatWorld().serverItemDefinition(item.itemIndex);
                String name = definition == null ? "物品 #" + item.itemIndex : definition.name;
                labels[i] = equipmentSlotName(item.slot) + "  " + name + "  "
                        + item.durability + "/" + item.maxDurability;
            }
            merchantDialog = new android.app.AlertDialog.Builder(getContext())
                    .setTitle("已装备物品")
                    .setItems(labels, (dialog, which) -> {
                        if (which < 0 || which >= items.size()) return;
                        com.mir2.android.engine.Mir2BagItemsDecoder.Item item = items.get(which);
                        new android.app.AlertDialog.Builder(getContext())
                                .setMessage("确认卸下 " + labels[which] + "？")
                                .setPositiveButton("卸下", (ignored, selected) ->
                                        executeSessionCommand(() -> {
                                            session.takeOffItem(item.slot);
                                            return Boolean.TRUE;
                                        }, (sent, failure) -> {
                                            if (failure != null) {
                                                loadError = "卸下装备失败：" + failure.getMessage();
                                            } else {
                                                Toast.makeText(getContext(), "已提交卸下装备请求",
                                                        Toast.LENGTH_SHORT).show();
                                                requestRemoteBagSync();
                                            }
                                            invalidate();
                                        }))
                                .setNegativeButton("取消", null)
                                .show();
                    })
                    .setNegativeButton("返回背包", null)
                    .create();
            merchantDialog.setOnDismissListener(ignored -> merchantDialog = null);
            merchantDialog.show();
        } catch (IOException | RuntimeException error) {
            loadError = "读取装备栏失败：" + error.getMessage();
            invalidate();
        }
    }

    private static String equipmentSlotName(int slot) {
        switch (slot) {
            case 0: return "衣服";
            case 1: return "武器";
            case 2: return "右手";
            case 3: return "项链";
            case 4: return "头盔";
            case 5: return "左手镯";
            case 6: return "右手镯";
            case 7: return "左戒指";
            case 8: return "右戒指";
            case 9: return "护符";
            case 10: return "腰带";
            case 11: return "靴子";
            case 12: return "宝石";
            default: return "装备槽 " + slot;
        }
    }

    private void showMerchantBagSelectionDialog(boolean repair) {
        if (worldScene == null) return;
        try {
            List<com.mir2.android.engine.Mir2BagItemsDecoder.Item> items =
                    worldScene.combatWorld().serverBagItems();
            if (items.isEmpty()) {
                Toast.makeText(getContext(), "背包中没有可操作物品", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] labels = new String[items.size()];
            for (int i = 0; i < items.size(); i++) {
                com.mir2.android.engine.Mir2BagItemsDecoder.Item item = items.get(i);
                com.mir2.android.engine.Mir2StandardItemDecoder.ItemDef definition =
                        worldScene.combatWorld().serverItemDefinition(item.itemIndex);
                String name = definition == null || definition.name.isEmpty()
                        ? "物品 #" + item.itemIndex : definition.name;
                labels[i] = name + "  耐久 " + item.durability + "/" + item.maxDurability;
            }
            merchantDialog = new android.app.AlertDialog.Builder(getContext())
                    .setTitle(repair ? "选择修理物品" : "选择出售物品")
                    .setItems(labels, (dialog, which) -> {
                        if (which < 0 || which >= items.size()) return;
                        com.mir2.android.engine.Mir2BagItemsDecoder.Item item = items.get(which);
                        new android.app.AlertDialog.Builder(getContext())
                                .setMessage((repair ? "确认修理" : "确认出售") + " 物品 #"
                                        + item.itemIndex + "？")
                                .setPositiveButton("确认", (ignored, result) ->
                                        executeSessionCommand(() -> {
                                            if (repair) session.repairMerchantItem(item.makeIndex);
                                            else session.sellMerchantItem(item.makeIndex);
                                            return Boolean.TRUE;
                                        }, (sent, failure) -> {
                                            if (failure != null) {
                                                loadError = (repair ? "修理" : "出售")
                                                        + "请求失败：" + failure.getMessage();
                                            } else {
                                                Toast.makeText(getContext(), repair
                                                        ? "已提交修理请求" : "已提交出售请求",
                                                        Toast.LENGTH_SHORT).show();
                                            }
                                            invalidate();
                                        }))
                                .setNegativeButton("取消", null)
                                .show();
                    })
                    .setNegativeButton("关闭", null)
                    .create();
            merchantDialog.setOnDismissListener(ignored -> merchantDialog = null);
            merchantDialog.show();
        } catch (IOException | RuntimeException error) {
            loadError = "读取服务器背包失败：" + error.getMessage();
            invalidate();
        }
    }

    private void showMerchantGoodsDialog(int npcId,
            List<com.mir2.android.engine.Mir2MerchantGoodsDecoder.Good> goods) {
        if (merchantDialog != null) merchantDialog.dismiss();
        if (goods == null || goods.isEmpty()) {
            Toast.makeText(getContext(), "商人没有可出售的商品", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[goods.size()];
        for (int i = 0; i < goods.size(); i++) {
            com.mir2.android.engine.Mir2MerchantGoodsDecoder.Good good = goods.get(i);
            labels[i] = good.name + "  " + good.price + " 金币  库存 " + good.stock;
        }
        merchantDialog = new android.app.AlertDialog.Builder(getContext())
                .setTitle("商人商品")
                .setItems(labels, (dialog, which) -> {
                    if (which < 0 || which >= goods.size()) return;
                    com.mir2.android.engine.Mir2MerchantGoodsDecoder.Good good = goods.get(which);
                    if (good.subMenu > 0) {
                        executeSessionCommand(() -> {
                            session.getMerchantDetailItems(npcId, 0, good.name);
                            return Boolean.TRUE;
                        }, (sent, failure) -> {
                            if (failure != null) loadError = "请求商品详情失败：" + failure.getMessage();
                            else Toast.makeText(getContext(), "正在读取 " + good.name + " 的商品详情",
                                    Toast.LENGTH_SHORT).show();
                            invalidate();
                        });
                    } else {
                        // Delphi buySelected: main-list stock field is forwarded as MakeIndex;
                        // detailed-list entries use the actual MakeIndex from TClientItem.
                        executeSessionCommand(() -> {
                            session.buyMerchantItem(npcId, good.stock, good.name);
                            return Boolean.TRUE;
                        }, (sent, failure) -> {
                            if (failure != null) loadError = "购买请求失败：" + failure.getMessage();
                            else Toast.makeText(getContext(), "已提交购买请求：" + good.name,
                                    Toast.LENGTH_SHORT).show();
                            invalidate();
                        });
                    }
                })
                .setNegativeButton("关闭", null)
                .create();
        merchantDialog.setOnDismissListener(ignored -> merchantDialog = null);
        merchantDialog.show();
    }

    private void showMerchantDetailGoodsDialog(int npcId,
            List<com.mir2.android.engine.Mir2MerchantDetailGoodsDecoder.Good> goods) {
        if (merchantDialog != null) merchantDialog.dismiss();
        if (goods == null || goods.isEmpty()) {
            Toast.makeText(getContext(), "该分类暂无可购买物品", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[goods.size()];
        for (int i = 0; i < goods.size(); i++) {
            com.mir2.android.engine.Mir2MerchantDetailGoodsDecoder.Good good = goods.get(i);
            labels[i] = good.name + "  " + good.price + " 金币";
        }
        merchantDialog = new android.app.AlertDialog.Builder(getContext())
                .setTitle("选择购买物品")
                .setItems(labels, (dialog, which) -> {
                    if (which < 0 || which >= goods.size()) return;
                    com.mir2.android.engine.Mir2MerchantDetailGoodsDecoder.Good good = goods.get(which);
                    executeSessionCommand(() -> {
                        session.buyMerchantItem(npcId, good.makeIndex, good.name);
                        return Boolean.TRUE;
                    }, (sent, failure) -> {
                        if (failure != null) loadError = "购买请求失败：" + failure.getMessage();
                        else Toast.makeText(getContext(), "已提交购买请求：" + good.name,
                                Toast.LENGTH_SHORT).show();
                        invalidate();
                    });
                })
                .setNegativeButton("返回", null)
                .create();
        merchantDialog.setOnDismissListener(ignored -> merchantDialog = null);
        merchantDialog.show();
    }

    private void showMerchantDialog(com.mir2.android.engine.Mir2MerchantDialog dialog) {
        if (dialog == null) return;
        if (merchantDialog != null) {
            merchantDialog.dismiss();
            merchantDialog = null;
        }
        int padding = Math.max(8, Math.round(16 * getResources().getDisplayMetrics().density));
        android.widget.LinearLayout content = new android.widget.LinearLayout(getContext());
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(padding, padding, padding, padding);
        for (com.mir2.android.engine.Mir2MerchantDialog.Line line : dialog.lines) {
            android.widget.LinearLayout row = new android.widget.LinearLayout(getContext());
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(line.centered
                    ? android.view.Gravity.CENTER_HORIZONTAL : android.view.Gravity.START);
            for (com.mir2.android.engine.Mir2MerchantDialog.Segment segment : line.segments) {
                if (segment.link == null || segment.link.isEmpty()) {
                    android.widget.TextView text = new android.widget.TextView(getContext());
                    text.setText(segment.text);
                    text.setTextSize(16);
                    row.addView(text, new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));
                } else {
                    final String linkTag = segment.link;
                    android.widget.Button choice = new android.widget.Button(getContext());
                    choice.setText(segment.text);
                    choice.setOnClickListener(v -> executeSessionCommand(() -> {
                        session.selectMerchantDialog(dialog.npcId, linkTag);
                        return Boolean.TRUE;
                    }, (sent, failure) -> {
                        if (failure != null) {
                            loadError = "商人选项发送失败：" + failure.getMessage();
                        } else if (Boolean.TRUE.equals(sent) && merchantDialog != null) {
                            merchantDialog.dismiss();
                            merchantDialog = null;
                        }
                        invalidate();
                    }));
                    row.addView(choice);
                }
            }
            content.addView(row);
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(getContext());
        scroll.addView(content);
        String title = dialog.npcName == null || dialog.npcName.isEmpty() ? "NPC" : dialog.npcName;
        merchantDialog = new android.app.AlertDialog.Builder(getContext())
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton("关闭", (ignored, which) -> merchantDialog = null)
                .create();
        merchantDialog.setOnDismissListener(ignored -> merchantDialog = null);
        merchantDialog.show();
    }

    private synchronized void startWorldEventPump() {
        stopWorldEventPump();
        if (session == null || !session.hasRemoteWorldEventStream()) return;
        worldEventPump = new Mir2WorldEventPump(session, command -> post(command),
                new Mir2WorldEventPump.Listener() {
                    @Override public void onEvents(List<com.mir2.android.engine.Mir2SessionResponse> events) {
                        for (com.mir2.android.engine.Mir2SessionResponse event : events) {
                            // ClientGetMapDescription stores Msg.Recog as the map music ID;
                            // the body is description text, not a music filename.
                            try {
                                if (event.ident == Mir2ProtocolMessageIds.SM_MAP_DESCRIPTION) {
                                    onServerMapDescription(event.recog);
                                } else if (event.ident == Mir2ProtocolMessageIds.SM_SEND_MY_MAGIC) {
                                    learnedMagics = com.mir2.android.engine.Mir2LearnedMagicDecoder.decode(event.body);
                                } else if (event.ident == Mir2ProtocolMessageIds.SM_ABILITY && worldScene != null) {
                                    worldScene.applyServerAbility(event.body.getBytes(
                                            java.nio.charset.StandardCharsets.ISO_8859_1));
                                } else if (event.ident == Mir2ProtocolMessageIds.SM_HEALTH_SPELL_CHANGED
                                        && worldScene != null && event.recog == session.worldActorId()) {
                                    worldScene.applyServerVitals(event.param, event.tag, event.series);
                                } else if (event.ident == Mir2ProtocolMessageIds.SM_STRUCK
                                        && worldScene != null && event.recog == session.worldActorId()) {
                                    worldScene.applyServerPlayerStruck(event.param, event.tag);
                                } else if ((event.ident == Mir2ProtocolMessageIds.SM_DEATH
                                        || event.ident == Mir2ProtocolMessageIds.SM_NOW_DEATH)
                                        && worldScene != null && event.recog == session.worldActorId()) {
                                    worldScene.applyServerPlayerDeath();
                                } else if (event.ident == Mir2ProtocolMessageIds.SM_ITEM_SHOW && worldScene != null) {
                                    worldScene.upsertServerGroundItem(event.recog,
                                            event.body.isEmpty() ? "地面物品" : event.body,
                                            event.param, event.tag, event.series);
                                } else if (event.ident == Mir2ProtocolMessageIds.SM_ITEM_HIDE && worldScene != null) {
                                    worldScene.removeServerGroundItem(event.recog);
                                } else {
                                    applyServerWorldEvent(event);
                                }
                            } catch (IOException | RuntimeException invalidWorldEvent) {
                                loadError = "RunGate 场景消息处理失败（" + event.ident + "）：" + invalidWorldEvent.getMessage();
                            }
                        }
                        if (!events.isEmpty()) invalidate();
                    }

                    @Override public void onFailure(IOException failure) {
                        loadError = "RunGate 消息接收中断：" + failure.getMessage();
                        invalidate();
                    }
                }, 50);
        worldEventPump.start();
    }

    private synchronized void stopWorldEventPump() {
        if (worldEventPump != null) {
            worldEventPump.close();
            worldEventPump = null;
        }
    }


    /** Supplies the Activity-owned audio service; a missing WAV table degrades to silence. */
    public synchronized void setAudioEngine(Mir2AudioEngine engine) {
        audioEngine = engine;
        if (engine == null) return;
        if (worldScene != null) {
            engine.stopBgm();
            onServerMapDescription(session == null ? -1 : session.worldMapMusicId());
        } else if (showingCharacterSelect) {
            playOriginalBgm("sellect-loop2.wav");
        } else {
            playOriginalBgm("log-in-long2.wav");
        }
    }

    private void playOriginalSound(int index) {
        Mir2AudioEngine engine = audioEngine;
        if (engine == null) return;
        try {
            engine.playSound(index, 1f);
        } catch (IOException | RuntimeException ignored) {
            // Sound is optional: missing/corrupt WAV files must never block gameplay.
        }
    }

    private void playOriginalBgm(String filename) {
        Mir2AudioEngine engine = audioEngine;
        if (engine == null) return;
        try { engine.playBgm(filename, 0.8f); }
        catch (IOException | RuntimeException ignored) {
            // Background music is optional and must never block the game flow.
        }
    }

    private void stopOriginalBgm() {
        Mir2AudioEngine engine = audioEngine;
        if (engine != null) {
            engine.stopBgm();
            engine.stopMapMusic();
        }
    }

    /** Original ClientGetMapDescription: Recog is the map music index; body remains map text. */
    public synchronized void onServerMapDescription(int mapMusicId) {
        Mir2AudioEngine engine = audioEngine;
        if (engine == null) return;
        if (mapMusicId < 0) {
            engine.stopMapMusic();
            return;
        }
        try { engine.playMapMusic(mapMusicId); }
        catch (IOException | RuntimeException ignored) {
            // Missing optional Music/<id>.mp3 never blocks world entry or movement.
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (frameCache == null || frameCache.isClosed()) {
            frameCache = new AndroidFrameCache(48L * 1024L * 1024L);
        }
        // onDetachedFromWindow() releases native/file resources. A View may be
        // detached and attached again without a new Activity instance, so do
        // not leave scene commands backed by a closed asset store after return.
        if (assets == null && Mir2ResourcePaths.defaultLocation().data().isDirectory()) {
            restoreResourcesAfterDetach();
        }
    }

    /**
     * Reopen file-backed resources after a temporary View detach without resetting
     * the mock protocol session or sending the user back to the login screen.
     */
    private synchronized void restoreResourcesAfterDetach() {
        if (frameCache == null || frameCache.isClosed()) {
            frameCache = new AndroidFrameCache(48L * 1024L * 1024L);
        }
        if (session == null) session = new Mir2MockLoginSession();
        Mir2ResourcePaths paths = Mir2ResourcePaths.defaultLocation();
        try {
            assets = new Mir2AssetStore(paths, 4, 192);
            Mir2LoginScene loginScene = new Mir2LoginScene(assets::readFrame);
            loginCommands = loginScene.buildCommands(loginAccount, loginPassword);
            serverScene = createServerSelectScene();
            showingServerSelect = session.stage() == Mir2MockLoginSession.Stage.SERVER_SELECT;
            showingCharacterSelect = session.stage() == Mir2MockLoginSession.Stage.CHARACTER_SELECT;
            selectedServerName = session.selectedServer();
            characterScene = null;
            if (showingServerSelect) {
                rebuildServerCommands();
            } else if (showingCharacterSelect) {
                characterScene = new Mir2CharacterSelectScene(assets::readFrame,
                        selectedServerName, session.characters());
                rebuildCharacterCommands();
            } else if (session.stage() == Mir2MockLoginSession.Stage.WORLD) {
                Mir2MockLoginSession.CharacterInfo selected = null;
                for (Mir2MockLoginSession.CharacterInfo item : session.characters()) {
                    if (item.id.equals(session.selectedCharacterId())) {
                        selected = item;
                        break;
                    }
                }
                if (selected == null) throw new IOException("selected character is missing after resource restore");
                worldScene = Mir2WorldScene.openMap(paths, session.worldMapName(), selected, 4, 192,
                        session.worldSpawnX(), session.worldSpawnY(), session.worldDirection(),
                        session.worldDress(), session.worldHair(), session.worldWeapon(), session.worldGender());
                startWorldEventPump();
                Mir2CombatWorld saved = savedCombatWorld;
                savedCombatWorld = null;
                if (saved != null && worldScene.canRestoreCombatWorld(saved)) {
                    worldScene.restoreCombatWorld(saved);
                    worldScene.setRunMode(savedRunMode);
                } else {
                    savedRunMode = false;
                    if (!session.hasRemoteWorldEventStream()) {
                        worldScene.seedLocalMockScenario();
                    }
                }
                lastWorldFrameTime = SystemClock.uptimeMillis();
                stopOriginalBgm();
                onServerMapDescription(session.worldMapMusicId());
            } else if (accountDialogMode != null) {
                // Preserve an in-progress register/change-password panel when Android
                // temporarily detaches and reattaches this View (e.g. window recreation).
                refreshLoginCommands();
            }
            loadError = null;
            if (worldScene == null) {
                playOriginalBgm(showingCharacterSelect ? "sellect-loop2.wav" : "log-in-long2.wav");
            }
        } catch (IOException | RuntimeException error) {
            closeWorldScene();
            closeAssets();
            loadError = "原版素材恢复失败：" + error.getMessage();
        }
        invalidate();
    }

    /** Summarizes discovered external archives when login assets cannot be opened. */
    private static String resourceCatalogDiagnostic(Mir2ResourcePaths paths) {
        try {
            Mir2ResourceCatalog.Catalog catalog = new Mir2ResourceCatalog(paths).scan();
            StringBuilder detail = new StringBuilder();
            detail.append("；资源配对=").append(catalog.pairs.size())
                    .append("，缺少索引=").append(catalog.missingIndexes.size())
                    .append("，孤立索引=").append(catalog.orphanIndexes.size());
            int shown = 0;
            for (Mir2ResourceCatalog.Pair pair : catalog.pairs) {
                if (shown++ >= 8) break;
                detail.append("；配对:").append(pair.image.getName())
                        .append("+").append(pair.index.getName());
            }
            shown = 0;
            for (java.io.File file : catalog.missingIndexes) {
                if (shown++ >= 4) break;
                detail.append("；缺索引:").append(file.getName());
            }
            shown = 0;
            for (java.io.File file : catalog.orphanIndexes) {
                if (shown++ >= 4) break;
                detail.append("；孤立索引:").append(file.getName());
            }
            return detail.toString();
        } catch (IOException | RuntimeException diagnosticError) {
            return "；资源目录扫描失败:" + diagnosticError.getMessage();
        }
    }

    /** Re-run after the platform storage permission flow returns. */
    public synchronized void reloadResources() {
        if (frameCache == null || frameCache.isClosed()) {
            frameCache = new AndroidFrameCache(48L * 1024L * 1024L);
        }
        closeAssets();
        savedCombatWorld = null;
        savedRunMode = false;
        bagSyncGate.reset();
        serverBagSnapshotReceived = false;
        serverEquipmentSnapshotReceived = false;
        closeWorldScene();
        resetJoystickState();
        if (session != null) session.close();
        session = new Mir2MockLoginSession();
        learnedMagics = Collections.emptyList();
        loginCommands = Collections.emptyList();
        loginAccount = Mir2LoginScene.DEFAULT_ACCOUNT;
        loginPassword = Mir2LoginScene.DEFAULT_PASSWORD;
        focusedLoginField = -1;
        accountDialogMode = null;
        focusedAccountField = -1;
        pressedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
        gestureStartAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
        gestureStartCharacterAction = Mir2CharacterSelectScene.Action.NONE;
        gestureStartServerIndex = -1;
        gestureStartServerClose = false;
        registerFields = new String[13];
        changeAccount = oldPassword = newPassword = newPasswordConfirmation = "";
        showingServerSelect = false;
        showingCharacterSelect = false;
        characterScene = null;
        selectedServerName = null;
        serverScene = null;
        Mir2ResourcePaths paths = Mir2ResourcePaths.defaultLocation();
        if (!paths.data().isDirectory()) {
            loadError = "缺少原始资源目录：/storage/emulated/0/mir2/data";
            invalidate();
            return;
        }
        try {
            assets = new Mir2AssetStore(paths, 4, 192);
            Mir2LoginScene scene = new Mir2LoginScene(assets::readFrame);
            loginCommands = scene.buildCommands(
                    loginAccount, loginPassword);
            serverScene = new Mir2ServerSelectScene(assets::readFrame,
                    java.util.Collections.singletonList(
                            new Mir2ServerSelectScene.Server("本地模拟区", 1)));
            loadError = null;
            playOriginalBgm("log-in-long2.wav");
        } catch (IOException | RuntimeException error) {
            closeAssets();
            loadError = "原版登录素材加载失败：" + error.getMessage()
                    + resourceCatalogDiagnostic(paths);
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;
        viewport.update(width, height, getResources().getDisplayMetrics().density);
        canvas.drawColor(0xff000000);
        int save = canvas.save();
        canvas.translate(viewport.offsetX(), viewport.offsetY());
        canvas.scale(viewport.scale(), viewport.scale());
        canvas.drawColor(0xff000000);
        if (loadError == null && worldScene != null) {
            try {
                long now = SystemClock.uptimeMillis();
                if (lastWorldFrameTime != 0) {
                    worldScene.advanceAnimation(Math.min(100, Math.max(0, now - lastWorldFrameTime)));
                }
                lastWorldFrameTime = now;
                if (joystickActive && joystickDirection >= 0) {
                    long movementInterval = worldScene.isRunMode()
                            ? com.mir2.android.engine.Mir2LocalProtocolServer.DEFAULT_RUN_INTERVAL_MS
                            : com.mir2.android.engine.Mir2LocalProtocolServer.DEFAULT_WALK_INTERVAL_MS;
                    if (now - lastMovementTick >= movementInterval && !movementCommandPending) {
                        // RunGate movement is a blocking request/response operation.
                        // Never perform it from onDraw: rendering and touch input must
                        // remain responsive while the server confirms each tile step.
                        executeMovementCommand(worldScene, joystickDirection);
                        lastMovementTick = now;
                    }
                }
                renderer.render(worldScene.buildCommands(), worldScene.camera(),
                        new AndroidCanvasRenderTarget(canvas, frameCache));
                postInvalidateOnAnimation();
            } catch (IOException | RuntimeException error) {
                loadError = "比奇地图运行失败：" + error.getMessage();
            }
        } else if (loadError == null && !loginCommands.isEmpty()) {
            if (showingCharacterSelect && characterScene != null) {
                long now = SystemClock.uptimeMillis();
                if (lastWorldFrameTime != 0) {
                    characterScene.advanceAnimation(Math.min(1000, Math.max(0, now - lastWorldFrameTime)));
                }
                lastWorldFrameTime = now;
                rebuildCharacterCommands();
                postInvalidateOnAnimation();
            }
            renderer.render(loginCommands, new com.mir2.android.engine.CameraSystem(0, 0),
                    new AndroidCanvasRenderTarget(canvas, frameCache));
        } else {
            AndroidCanvasRenderTarget target = new AndroidCanvasRenderTarget(canvas, frameCache);
            target.text("MIR2 ORIGINAL CLIENT", 18, 34, 18, 0xffffffff);
            target.text(loadError == null ? "Login assets are unavailable." : loadError,
                    18, 66, 13, 0xffffcc80);
            target.text("Required external assets: /storage/emulated/0/mir2/data",
                    18, 94, 12, 0xffcccccc);
            target.endFrame();
        }
        canvas.restoreToCount(save);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (loadError != null || sessionCommandPending) return true;
        int motionAction = event.getActionMasked();
        // Reject touches that begin in the letterbox before converting them to
        // logical coordinates. Once a gesture starts inside the canvas, allow
        // MOVE/UP outside it so joystick drags can still be released normally.
        if (motionAction == MotionEvent.ACTION_DOWN
                && !viewport.isInsideCanvas(event.getX(), event.getY())) {
            return false;
        }
        // CANCEL may be delivered with zero pointers (for example when the
        // window loses the gesture). Never query coordinates in that case:
        // release every screen's pressed control and leave the world idle.
        if (motionAction == MotionEvent.ACTION_CANCEL || event.getPointerCount() == 0) {
            if (worldScene != null) stopJoystick();
            if (accountDialogMode != null) {
                pressedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
                gestureStartAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
                refreshLoginCommands();
            }
            if (showingCharacterSelect && characterScene != null) {
                characterScene.setPressedAction(Mir2CharacterSelectScene.Action.NONE);
                gestureStartCharacterAction = Mir2CharacterSelectScene.Action.NONE;
                rebuildCharacterCommands();
            }
            if (showingServerSelect && serverScene != null) {
                pressedServerIndex = -1;
                pressedServerClose = false;
                gestureStartServerIndex = -1;
                gestureStartServerClose = false;
                rebuildServerCommands();
            }
            invalidate();
            return true;
        }
        // The joystick finger remains captured while a second finger may tap
        // the run/walk control. Android reports that tap as POINTER_DOWN, so
        // inspect the action pointer independently instead of routing it as
        // joystick movement or replacing the active joystick pointer.
        if (worldScene != null && joystickActive
                && motionAction == MotionEvent.ACTION_POINTER_DOWN) {
            int actionIndex = event.getActionIndex();
            CanvasViewport.Point secondary = viewport.physicalToLogical(
                    event.getX(actionIndex), event.getY(actionIndex));
            if (Mir2TouchZones.isRunToggle(secondary.x, secondary.y)) {
                worldScene.toggleRunMode();
                invalidate();
            } else if (Mir2TouchZones.isBagButton(secondary.x, secondary.y)) {
                showWorldBagDialog();
            } else if (Mir2TouchZones.isInteractButton(secondary.x, secondary.y)) {
                performWorldInteraction();
            } else if (Mir2TouchZones.isSkillButton(secondary.x, secondary.y)) {
                performWorldSkill();
            } else if (Mir2TouchZones.isAttackButton(secondary.x, secondary.y)) {
                performWorldAttack();
            }
            return true;
        }
        int pointerIndex = 0;
        if (worldScene != null && joystickActive) {
            pointerIndex = event.findPointerIndex(activeJoystickPointerId);
            if (motionAction == MotionEvent.ACTION_POINTER_UP
                    && event.getPointerId(event.getActionIndex()) == activeJoystickPointerId) {
                stopJoystick();
                invalidate();
                return true;
            }
            if ((motionAction == MotionEvent.ACTION_MOVE
                    || motionAction == MotionEvent.ACTION_POINTER_DOWN
                    || motionAction == MotionEvent.ACTION_POINTER_UP) && pointerIndex < 0) {
                stopJoystick();
                invalidate();
                return true;
            }
        }
        if (pointerIndex < 0 || pointerIndex >= event.getPointerCount()) pointerIndex = 0;
        CanvasViewport.Point point = viewport.physicalToLogical(event.getX(pointerIndex), event.getY(pointerIndex));
        if (worldScene != null) {
            handleWorldTouch(point.x, point.y, motionAction, event.getPointerId(pointerIndex));
            return true;
        }
        if (accountDialogMode != null
                && (motionAction == MotionEvent.ACTION_DOWN || motionAction == MotionEvent.ACTION_MOVE)) {
            try {
                pressedAccountDialogAction = buildAccountDialog().hit(point.x, point.y);
                if (motionAction == MotionEvent.ACTION_DOWN) {
                    gestureStartAccountDialogAction = pressedAccountDialogAction;
                }
                refreshLoginCommands();
            } catch (IOException error) {
                loadError = "账号面板按下素材加载失败：" + error.getMessage();
            }
            invalidate();
            return true;
        }
        Mir2AccountDialogScene.Action releasedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
        if (accountDialogMode != null && motionAction == MotionEvent.ACTION_UP) {
            releasedAccountDialogAction = gestureStartAccountDialogAction;
            gestureStartAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
            pressedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
            refreshLoginCommands();
        }
        if (showingServerSelect && serverScene != null) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                try {
                    pressedServerClose = serverScene.hitClose(point.x, point.y);
                    int hit = pressedServerClose ? -1 : serverScene.hitServer(point.x, point.y);
                    if (action == MotionEvent.ACTION_DOWN) {
                        gestureStartServerClose = pressedServerClose;
                        gestureStartServerIndex = hit;
                    }
                    if (hit != pressedServerIndex) {
                        pressedServerIndex = hit;
                        loginCommands = serverScene.buildCommands(pressedServerIndex);
                        invalidate();
                    }
                } catch (IOException error) {
                    loadError = "区服按钮状态素材加载失败：" + error.getMessage();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                pressedServerIndex = -1;
                pressedServerClose = false;
                rebuildServerCommands();
                invalidate();
                return true;
            }
        }
        Mir2CharacterSelectScene.Action releasedCharacterAction = Mir2CharacterSelectScene.Action.NONE;
        if (showingCharacterSelect && characterScene != null) {
            if (motionAction == MotionEvent.ACTION_DOWN || motionAction == MotionEvent.ACTION_MOVE) {
                try {
                    pressedCharacterAction = characterScene.hitAction(point.x, point.y);
                } catch (IOException error) {
                    loadError = "角色按钮命中区域加载失败：" + error.getMessage();
                    invalidate();
                    return true;
                }
                if (motionAction == MotionEvent.ACTION_DOWN) {
                    gestureStartCharacterAction = pressedCharacterAction;
                }
                characterScene.setPressedAction(pressedCharacterAction);
                rebuildCharacterCommands();
                invalidate();
                return true;
            }
            if (motionAction == MotionEvent.ACTION_CANCEL) {
                pressedCharacterAction = Mir2CharacterSelectScene.Action.NONE;
                gestureStartCharacterAction = Mir2CharacterSelectScene.Action.NONE;
                characterScene.setPressedAction(Mir2CharacterSelectScene.Action.NONE);
                rebuildCharacterCommands();
                invalidate();
                return true;
            }
            if (motionAction == MotionEvent.ACTION_UP) {
                releasedCharacterAction = gestureStartCharacterAction;
                gestureStartCharacterAction = Mir2CharacterSelectScene.Action.NONE;
                pressedCharacterAction = Mir2CharacterSelectScene.Action.NONE;
                characterScene.setPressedAction(Mir2CharacterSelectScene.Action.NONE);
                rebuildCharacterCommands();
            }
        }
        if (event.getActionMasked() != MotionEvent.ACTION_UP || loginCommands.isEmpty()) return true;
        try {
            if (showingCharacterSelect) {
                if (characterScene.hitCreateNameField(point.x, point.y)) {
                    requestFocus();
                    InputMethodManager input = (InputMethodManager) getContext()
                            .getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (input != null) input.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
                    return true;
                }
                Mir2CharacterSelectScene.Action action = characterScene.hitAction(point.x, point.y);
                // A button activates only when the pointer is released on the same
                // hit target where the press began. Tapping/dragging across controls
                // must not accidentally activate the release target.
                if (action != releasedCharacterAction) action = Mir2CharacterSelectScene.Action.NONE;
                if (action != Mir2CharacterSelectScene.Action.NONE) playOriginalSound(SOUND_ROCK_BUTTON);
                switch (action) {
                    case SELECT_FIRST:
                    case SELECT_SECOND:
                        int slot = action == Mir2CharacterSelectScene.Action.SELECT_FIRST ? 0 : 1;
                        if (characterScene.select(slot)) {
                            // Slot highlighting is local UI state; CM_SELCHR is sent only by START.
                            rebuildCharacterCommands();
                        }
                        break;
                    case CREATE:
                        if (session.characters().size() >= Mir2CharacterSelectScene.MAX_CHARACTERS) {
                            Toast.makeText(getContext(), "最多创建两个角色", Toast.LENGTH_SHORT).show();
                            break;
                        }
                        characterScene.beginCreate();
                        rebuildCharacterCommands();
                        break;
                    case CREATE_OK:
                        // Submit to the mock server first; only rebuild the visible slots after CM_NEWCHR
                        // and the authoritative CM_QUERYCHR refresh have both succeeded.
                        String requestedName = characterScene.createName().trim();
                        if (requestedName.isEmpty() || requestedName.length() > 14
                                || requestedName.indexOf('/') >= 0) {
                            Toast.makeText(getContext(), "角色名需为1至14个字符，且不能包含 /",
                                    Toast.LENGTH_SHORT).show();
                            break;
                        }
                        Mir2MockLoginSession.Job requestedJob = characterScene.createJob();
                        Mir2MockLoginSession.Gender requestedGender = characterScene.createGender();
                        executeSessionCommand(() -> {
                            session.createCharacter(requestedName, requestedJob, requestedGender);
                            return true;
                        }, (created, failure) -> {
                            if (failure != null || !Boolean.TRUE.equals(created)) {
                                Toast.makeText(getContext(), "角色名已存在或服务器拒绝创建"
                                                + (failure == null ? "" : "：" + failure.getMessage()),
                                        Toast.LENGTH_LONG).show();
                                return;
                            }
                            hideLoginKeyboard();
                            characterScene.cancelCreate();
                            characterScene = new Mir2CharacterSelectScene(assets::readFrame,
                                    session.selectedServer(), session.characters());
                            characterScene.select(session.characters().size() - 1);
                            rebuildCharacterCommands();
                        });
                        break;
                    case CREATE_CLOSE:
                        hideLoginKeyboard();
                        characterScene.cancelCreate();
                        rebuildCharacterCommands();
                        break;
                    case JOB_WARRIOR:
                        characterScene.setCreateJob(Mir2MockLoginSession.Job.WARRIOR);
                        rebuildCharacterCommands();
                        break;
                    case JOB_MAGE:
                        characterScene.setCreateJob(Mir2MockLoginSession.Job.MAGE);
                        rebuildCharacterCommands();
                        break;
                    case JOB_TAOIST:
                        characterScene.setCreateJob(Mir2MockLoginSession.Job.TAOIST);
                        rebuildCharacterCommands();
                        break;
                    case GENDER_MALE:
                        characterScene.setCreateGender(Mir2MockLoginSession.Gender.MALE);
                        rebuildCharacterCommands();
                        break;
                    case GENDER_FEMALE:
                        characterScene.setCreateGender(Mir2MockLoginSession.Gender.FEMALE);
                        rebuildCharacterCommands();
                        break;
                    case START:
                        int startIndex = characterScene.selectedIndex();
                        if (startIndex >= 0 && startIndex < session.characters().size()) {
                            Mir2MockLoginSession.CharacterInfo selectedCharacter = session.characters().get(startIndex);
                            executeSessionCommand(() -> session.selectCharacter(selectedCharacter.id)
                                            && session.enterWorld(Mir2ResourcePaths.defaultLocation()),
                                    (entered, failure) -> {
                                        if (failure != null || !Boolean.TRUE.equals(entered)) {
                                            Toast.makeText(getContext(), "进入游戏失败"
                                                            + (failure == null ? "" : "：" + failure.getMessage()),
                                                    Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        // The gate's SM_NEWMAP + SM_LOGON response is authoritative.
                                        try {
                                            bagSyncGate.reset();
                                            serverBagSnapshotReceived = false;
                                            serverEquipmentSnapshotReceived = false;
                                            worldScene = Mir2WorldScene.openMap(Mir2ResourcePaths.defaultLocation(),
                                                    session.worldMapName(), selectedCharacter, 4, 192,
                                                    session.worldSpawnX(), session.worldSpawnY(), session.worldDirection(),
                                                    session.worldDress(), session.worldHair(), session.worldWeapon(), session.worldGender());
                                            startWorldEventPump();
                                            if (session.hasRemoteWorldEventStream()) {
                                                requestRemoteBagSync();
                                            }
                                            if (!session.hasRemoteWorldEventStream()) {
                                                worldScene.seedLocalMockScenario();
                                            }
                                            lastWorldFrameTime = SystemClock.uptimeMillis();
                                            stopOriginalBgm();
                                            onServerMapDescription(session.worldMapMusicId());
                                            characterScene = null;
                                        } catch (IOException | RuntimeException openFailure) {
                                            Toast.makeText(getContext(), "地图加载失败：" + openFailure.getMessage(),
                                                    Toast.LENGTH_LONG).show();
                                        }
                                    });
                        }
                        break;
                    case DELETE:
                        if (characterScene.requestDelete()) rebuildCharacterCommands();
                        break;
                    case DELETE_CONFIRM:
                        int selectedIndex = characterScene.selectedIndex();
                        if (selectedIndex >= 0 && selectedIndex < session.characters().size()) {
                            String characterId = session.characters().get(selectedIndex).id;
                            // Keep the confirmation dialog intact unless the gate confirms deletion
                            // and its subsequent character-list refresh succeeds.
                            executeSessionCommand(() -> session.deleteCharacter(characterId),
                                    (deleted, failure) -> {
                                        if (failure != null) {
                                            Toast.makeText(getContext(), "删除角色通信失败：" + failure.getMessage(),
                                                    Toast.LENGTH_LONG).show();
                                            rebuildCharacterCommands();
                                        } else if (Boolean.TRUE.equals(deleted)) {
                                            characterScene.confirmDelete();
                                            characterScene = new Mir2CharacterSelectScene(assets::readFrame,
                                                    session.selectedServer(), session.characters());
                                            rebuildCharacterCommands();
                                        } else {
                                            rebuildCharacterCommands();
                                        }
                                    });
                        }
                        break;
                    case DELETE_NO:
                    case DELETE_CANCEL:
                        characterScene.cancelDelete();
                        rebuildCharacterCommands();
                        break;
                    case EXIT:
                        closeLoginClient();
                        return true;
                    default:
                        break;
                }
                invalidate();
            } else if (showingServerSelect) {
                boolean closeRequested = gestureStartServerClose;
                boolean closeReleased = serverScene.hitClose(point.x, point.y);
                int pressedIndex = gestureStartServerIndex;
                int releasedIndex = serverScene.hitServer(point.x, point.y);
                boolean hadPressedServer = pressedIndex >= 0;
                int selected = hadPressedServer && releasedIndex == pressedIndex ? releasedIndex : -1;
                pressedServerIndex = -1;
                pressedServerClose = false;
                gestureStartServerIndex = -1;
                gestureStartServerClose = false;
                if (closeRequested && closeReleased) {
                    closeLoginClient();
                    return true;
                }
                if (selected >= 0) {
                    executeSessionCommand(() -> session.selectServer(selected), (selectedOk, failure) -> {
                        if (failure != null) {
                            Toast.makeText(getContext(), "选择区服通信失败：" + failure.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        } else if (Boolean.TRUE.equals(selectedOk)) {
                            playOriginalSound(SOUND_ROCK_BUTTON);
                            selectedServerName = session.selectedServer();
                            characterScene = new Mir2CharacterSelectScene(assets::readFrame,
                                    selectedServerName, session.characters());
                            rebuildCharacterCommands();
                            showingServerSelect = false;
                            showingCharacterSelect = true;
                            playOriginalBgm("sellect-loop2.wav");
                        } else {
                            Toast.makeText(getContext(), "区服选择失败", Toast.LENGTH_SHORT).show();
                        }
                    });
                } else if (hadPressedServer) {
                    // Restore the normal button frame when a press is released
                    // outside a server row, rather than leaving it visually stuck.
                    rebuildServerCommands();
                    invalidate();
                }
            } else {
                if (accountDialogMode != null) {
                    Mir2AccountDialogScene dialog = buildAccountDialog();
                    Mir2AccountDialogScene.Action action = dialog.hit(point.x, point.y);
                    // Match release to the original pressed target, just like the
                    // other original UI screens; dragging across dialog controls
                    // must not submit or cancel a different action.
                    if (action != releasedAccountDialogAction) action = Mir2AccountDialogScene.Action.NONE;
                    if (action != Mir2AccountDialogScene.Action.NONE) playOriginalSound(SOUND_NORMAL_BUTTON);
                    if (action == Mir2AccountDialogScene.Action.SUBMIT) {
                        if (accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER) {
                            submitRegistration();
                        } else if (!validProtocolCredential(changeAccount.trim())
                                || !validProtocolCredential(oldPassword)
                                || !validProtocolCredential(newPassword)) {
                            Toast.makeText(getContext(), "账号和密码仅支持3至10位英文字母、数字或下划线", Toast.LENGTH_SHORT).show();
                        } else {
                            final Mir2AccountDialogScene.Mode submittedMode = accountDialogMode;
                            final String account = changeAccount;
                            final String oldValue = oldPassword;
                            final String newValue = newPassword;
                            final String confirmation = newPasswordConfirmation;
                            executeSessionCommand(() -> session.changePassword(
                                    account, oldValue, newValue, confirmation),
                                    (success, failure) -> finishAccountDialogSubmission(
                                            Boolean.TRUE.equals(success), failure, submittedMode));
                        }
                    } else if (action == Mir2AccountDialogScene.Action.CANCEL
                            || action == Mir2AccountDialogScene.Action.CLOSE) {
                        accountDialogMode = null;
                        focusedAccountField = -1;
                        pressedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
                        hideLoginKeyboard();
                        refreshLoginCommands();
                    } else {
                        int fieldIndex = accountFieldIndex(action);
                        if (fieldIndex >= 0) {
                            focusedAccountField = fieldIndex;
                            requestLoginKeyboard();
                        }
                    }
                    invalidate();
                    return true;
                }
                Mir2LoginScene scene = new Mir2LoginScene(assets::readFrame);
                if (Mir2OriginalUiManifest.loginButtonHitZones().get(1).contains(point.x, point.y)
                        || Mir2OriginalUiManifest.loginButtonHitZones().get(2).contains(point.x, point.y)
                        || scene.hitSubmit(point.x, point.y)) {
                    playOriginalSound(SOUND_NORMAL_BUTTON);
                }
                if (Mir2OriginalUiManifest.loginButtonHitZones().get(1).contains(point.x, point.y)) {
                    accountDialogMode = Mir2AccountDialogScene.Mode.CHANGE_PASSWORD;
                    pressedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
                    changeAccount = oldPassword = newPassword = newPasswordConfirmation = "";
                    focusedLoginField = -1; focusedAccountField = 0; refreshLoginCommands();
                    requestLoginKeyboard();
                    return true;
                }
                if (Mir2OriginalUiManifest.loginButtonHitZones().get(2).contains(point.x, point.y)) {
                    accountDialogMode = Mir2AccountDialogScene.Mode.REGISTER;
                    pressedAccountDialogAction = Mir2AccountDialogScene.Action.NONE;
                    registerFields = new String[13];
                    focusedLoginField = -1; focusedAccountField = 0; refreshLoginCommands();
                    requestLoginKeyboard();
                    return true;
                }
                if (Mir2OriginalUiManifest.loginButtonHitZones().get(3).contains(point.x, point.y)) {
                    // DLoginClose is the original login-screen close control, not a dialog cancel.
                    closeLoginClient();
                    return true;
                }
                if (Mir2OriginalUiManifest.accountField().contains(point.x, point.y)) {
                    focusedLoginField = 0;
                    requestLoginKeyboard();
                    return true;
                }
                if (Mir2OriginalUiManifest.passwordField().contains(point.x, point.y)) {
                    focusedLoginField = 1;
                    requestLoginKeyboard();
                    return true;
                }
                focusedLoginField = -1;
                if (scene.hitSubmit(point.x, point.y)) {
                    hideLoginKeyboard();
                    // Preserve the exact password entered by the player. Character
                    // substitution silently changed valid credentials and made registered
                    // accounts impossible to authenticate when they contained these chars.
                    if (!validProtocolCredential(loginAccount.trim())
                            || !validProtocolCredential(loginPassword)) {
                        Toast.makeText(getContext(), "账号和密码仅支持3至10位英文字母、数字或下划线", Toast.LENGTH_SHORT).show();
                    } else {
                        final String account = loginAccount.trim().toLowerCase(java.util.Locale.ROOT);
                        final String password = loginPassword;
                        executeSessionCommand(() -> session.submitLogin(account, password),
                                (success, failure) -> {
                                    if (failure != null) {
                                        Toast.makeText(getContext(), "登录通信失败：" + failure.getMessage(),
                                                Toast.LENGTH_LONG).show();
                                    } else if (Boolean.TRUE.equals(success)) {
                                        rebuildServerCommands();
                                        showingServerSelect = true;
                                    } else {
                                        Toast.makeText(getContext(), "账号或密码错误", Toast.LENGTH_SHORT).show();
                                    }
                                });
                    }
                }
            }
        } catch (IOException | RuntimeException error) {
            loadError = "原版区服素材加载失败：" + error.getMessage();
            invalidate();
        }
        return true;
    }

    @Override public boolean onCheckIsTextEditor() {
        return (showingCharacterSelect && characterScene != null && characterScene.isCreateMode())
                || (accountDialogMode != null && focusedAccountField >= 0)
                || (!showingServerSelect && !showingCharacterSelect && worldScene == null && accountDialogMode == null && focusedLoginField >= 0);
    }

    @Override public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        if (!onCheckIsTextEditor()) return null;
        boolean creatingCharacter = showingCharacterSelect && characterScene != null && characterScene.isCreateMode();
        boolean editingAccountDialog = accountDialogMode != null && focusedAccountField >= 0;
        // Account identifiers and passwords are case-sensitive protocol fields;
        // do not let the IME silently capitalize or suggest replacements.
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if (editingAccountDialog && accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER) {
            if (focusedAccountField == 5) {
                // Original client expects the literal yyyy/MM/dd representation.
                // Keep a text keyboard so IMEs do not silently localize/reorder it.
                outAttrs.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
            } else if (focusedAccountField == 10 || focusedAccountField == 11) {
                outAttrs.inputType = InputType.TYPE_CLASS_PHONE;
            } else if (focusedAccountField == 12) {
                outAttrs.inputType = InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
            }
        }
        if ((!creatingCharacter && !editingAccountDialog && focusedLoginField == 1)
                || (editingAccountDialog && accountDialogFieldIsPassword())) {
            outAttrs.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        }
        outAttrs.imeOptions = EditorInfo.IME_ACTION_DONE;
        return new BaseInputConnection(this, false) {
            @Override public boolean commitText(CharSequence text, int newCursorPosition) {
                String current = creatingCharacter ? characterScene.createName()
                        : (editingAccountDialog ? accountDialogFieldValue()
                        : (focusedLoginField == 0 ? loginAccount : loginPassword));
                String incoming = text == null ? "" : text.toString();
                // Never silently rewrite typed credentials. Unsupported protocol characters
                // are rejected at submit time with an explicit validation message.
                String next = current + incoming;
                if (creatingCharacter) {
                    if (next.length() <= 14) characterScene.setCreateName(next);
                    refreshCharacterCommands();
                } else if (editingAccountDialog) {
                    int maxLength = accountDialogFieldMaxLength();
                    if (next.length() <= maxLength) setAccountDialogFieldValue(next);
                    refreshLoginCommands();
                } else {
                    int maxLength = 10; // Original Delphi login ID and password edit boxes both cap at 10.
                    if (next.length() <= maxLength) {
                        if (focusedLoginField == 0) loginAccount = next;
                        else loginPassword = next;
                    }
                    refreshLoginCommands();
                }
                return true;
            }
            @Override public boolean performEditorAction(int actionCode) {
                if (actionCode == EditorInfo.IME_ACTION_DONE
                        || actionCode == EditorInfo.IME_ACTION_NEXT
                        || actionCode == EditorInfo.IME_ACTION_GO) {
                    if (editingAccountDialog) {
                        advanceAccountDialogField();
                    } else if (!creatingCharacter && focusedLoginField == 0) {
                        focusedLoginField = 1;
                        requestLoginKeyboard();
                    } else {
                        hideLoginKeyboard();
                    }
                    return true;
                }
                return false;
            }
            @Override public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                String current = creatingCharacter ? characterScene.createName()
                        : (editingAccountDialog ? accountDialogFieldValue()
                        : (focusedLoginField == 0 ? loginAccount : loginPassword));
                int end = Math.max(0, current.length() - Math.max(1, beforeLength));
                String next = current.substring(0, end);
                if (creatingCharacter) {
                    characterScene.setCreateName(next);
                    refreshCharacterCommands();
                } else if (editingAccountDialog) {
                    setAccountDialogFieldValue(next);
                    refreshLoginCommands();
                } else {
                    if (focusedLoginField == 0) loginAccount = next;
                    else loginPassword = next;
                    refreshLoginCommands();
                }
                return true;
            }
        };
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (onCheckIsTextEditor() && keyCode == KeyEvent.KEYCODE_DEL) {
            boolean editingAccountDialog = accountDialogMode != null && focusedAccountField >= 0;
            String current = showingCharacterSelect ? characterScene.createName()
                    : (editingAccountDialog ? accountDialogFieldValue()
                    : (focusedLoginField == 0 ? loginAccount : loginPassword));
            if (!current.isEmpty()) {
                String next = current.substring(0, current.length() - 1);
                if (showingCharacterSelect) {
                    characterScene.setCreateName(next);
                    refreshCharacterCommands();
                } else if (editingAccountDialog) {
                    setAccountDialogFieldValue(next);
                    refreshLoginCommands();
                } else {
                    if (focusedLoginField == 0) loginAccount = next;
                    else loginPassword = next;
                    refreshLoginCommands();
                }
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void closeLoginClient() {
        Context context = getContext();
        if (context instanceof Activity) ((Activity) context).finish();
    }

    private void requestLoginKeyboard() {
        requestFocus();
        InputMethodManager input = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (input != null) {
            input.restartInput(this);
            input.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideLoginKeyboard() {
        InputMethodManager input = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (input != null) input.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    private Mir2AccountDialogScene buildAccountDialog() {
        Mir2AccountDialogScene dialog;
        if (accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER) {
            dialog = new Mir2AccountDialogScene(assets::readFrame, accountDialogMode,
                    registerFields, focusedAccountField);
        } else {
            dialog = new Mir2AccountDialogScene(assets::readFrame, accountDialogMode,
                    new String[]{changeAccount, oldPassword, newPassword, newPasswordConfirmation});
        }
        dialog.setPressedAction(pressedAccountDialogAction);
        return dialog;
    }

    private int accountFieldIndex(Mir2AccountDialogScene.Action action) {
        switch (action) {
            case ACCOUNT: return 0;
            case PASSWORD:
            case OLD_PASSWORD: return 1;
            case CONFIRM: return accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER ? 2 : 3;
            case NEW_PASSWORD: return 2;
            case NAME: return 3;
            case ID_NUMBER: return 4;
            case BIRTH: return 5;
            case QUESTION1: return 6;
            case ANSWER1: return 7;
            case QUESTION2: return 8;
            case ANSWER2: return 9;
            case PHONE: return 10;
            case MOBILE: return 11;
            case EMAIL: return 12;
            default: return -1;
        }
    }

    private void advanceAccountDialogField() {
        if (focusedAccountField < 0 || accountDialogMode == null
                || !validateAccountDialogField(focusedAccountField)) return;
        int count = accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER ? 13 : 4;
        focusedAccountField = (focusedAccountField + 1) % count;
        refreshLoginCommands();
        requestLoginKeyboard();
    }

    private boolean validateAccountDialogField(int index) {
        String value = accountDialogFieldValue();
        if (accountDialogMode == Mir2AccountDialogScene.Mode.CHANGE_PASSWORD) {
            if (value.trim().isEmpty()) return false;
            if (index == 3 && !newPassword.equals(newPasswordConfirmation)) {
                focusedAccountField = 2;
                refreshLoginCommands();
                requestLoginKeyboard();
                Toast.makeText(getContext(), "两次确认不一致，请重新输入", Toast.LENGTH_SHORT).show();
                return false;
            }
            return true;
        }
        if (index == 0) {
            String account = value.trim();
            if (account.length() < 3) {
                Toast.makeText(getContext(), "输入账号的长度必须至少3位.", Toast.LENGTH_SHORT).show();
                return false;
            }
            registerFields[0] = account;
            return true;
        }
        if (index == 1) {
            if (value.length() >= 4) return true;
            Toast.makeText(getContext(), "密码长度必须至少4位.", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (index == 2) {
            if (value.equals(registerFields[1])) return true;
            Toast.makeText(getContext(), "两次输入的密码不一致，请重新输入.", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (index == 5) return validRegistrationBirth(value);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return false;
        registerFields[index] = trimmed;
        return true;
    }

    private boolean validRegistrationBirth(String value) {
        String[] parts = value.split("/", -1);
        if (parts.length != 3) return false;
        try {
            int year = Integer.parseInt(parts[0]);
            int month = Integer.parseInt(parts[1]);
            int day = Integer.parseInt(parts[2]);
            if (year <= 1890 || year > 2101 || month < 1 || month > 12 || day < 1 || day > 31) {
                return false;
            }
            // Validate the actual calendar date (including leap years and month lengths).
            // Range checks alone incorrectly accepted dates such as 2026/02/31.
            java.util.GregorianCalendar calendar = new java.util.GregorianCalendar();
            calendar.setLenient(false);
            calendar.clear();
            calendar.set(year, month - 1, day, 0, 0, 0);
            calendar.getTime();
            return true;
        } catch (IllegalArgumentException invalidDate) {
            return false;
        }
    }

    private static boolean validProtocolCredential(String value) {
        return value != null && value.matches("[A-Za-z0-9_]{3,10}");
    }

    private boolean accountDialogFieldIsPassword() {
        if (accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER) {
            return focusedAccountField == 1 || focusedAccountField == 2;
        }
        return focusedAccountField == 1 || focusedAccountField == 2 || focusedAccountField == 3;
    }

    private int accountDialogFieldMaxLength() {
        return buildAccountDialog().maxLength(focusedAccountField);
    }

    private String accountDialogFieldValue() {
        if (accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER) {
            return focusedAccountField >= 0 && focusedAccountField < registerFields.length
                    && registerFields[focusedAccountField] != null
                    ? registerFields[focusedAccountField] : "";
        }
        return focusedAccountField == 0 ? changeAccount : focusedAccountField == 1 ? oldPassword
                : focusedAccountField == 2 ? newPassword : newPasswordConfirmation;
    }

    private void setAccountDialogFieldValue(String value) {
        if (accountDialogMode == Mir2AccountDialogScene.Mode.REGISTER) {
            if (focusedAccountField >= 0 && focusedAccountField < registerFields.length) {
                int max = accountDialogFieldMaxLength();
                registerFields[focusedAccountField] = value.length() <= max ? value : value.substring(0, max);
            }
        } else {
            int max = accountDialogFieldMaxLength();
            String bounded = value.length() <= max ? value : value.substring(0, max);
            if (focusedAccountField == 0) changeAccount = bounded;
            else if (focusedAccountField == 1) oldPassword = bounded;
            else if (focusedAccountField == 2) newPassword = bounded;
            else if (focusedAccountField == 3) newPasswordConfirmation = bounded;
        }
    }

    private boolean submitRegistration() {
        String account = registerFields[0] == null ? "" : registerFields[0].trim();
        String password = registerFields[1] == null ? "" : registerFields[1];
        String confirmation = registerFields[2] == null ? "" : registerFields[2];
        if (!validProtocolCredential(account)) {
            Toast.makeText(getContext(), "账号仅支持3至10位英文字母、数字或下划线", Toast.LENGTH_SHORT).show();
            return focusRegistrationField(0);
        }
        if (!validRegistrationBirth(registerFields[5] == null ? "" : registerFields[5])) {
            return focusRegistrationField(5);
        }
        if (!validProtocolCredential(password)) {
            Toast.makeText(getContext(), "密码仅支持3至10位英文字母、数字或下划线", Toast.LENGTH_SHORT).show();
            return focusRegistrationField(1);
        }
        if (!password.equals(confirmation)) return focusRegistrationField(2);
        for (int index : new int[]{6, 7, 8, 9, 3, 4}) {
            if (blank(index)) return focusRegistrationField(index);
        }
        registerFields[0] = account.toLowerCase(java.util.Locale.ROOT);
        // The original 10th-anniversary form trims only the two answers and email.
        for (int index : new int[]{7, 9, 12}) {
            if (registerFields[index] != null) registerFields[index] = registerFields[index].trim();
        }
        final String submittedAccount = registerFields[0];
        final String[] submittedFields = java.util.Arrays.copyOf(registerFields, registerFields.length);
        executeSessionCommand(() -> session.registerAccount(
                submittedAccount, password, confirmation, submittedFields),
                (success, failure) -> finishAccountDialogSubmission(
                        Boolean.TRUE.equals(success), failure, Mir2AccountDialogScene.Mode.REGISTER));
        return true;
    }

    private void finishAccountDialogSubmission(boolean success, Exception failure,
                                               Mir2AccountDialogScene.Mode submittedMode) {
        if (failure != null) {
            Toast.makeText(getContext(), "提交通信失败：" + failure.getMessage(),
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(getContext(), success
                    ? (submittedMode == Mir2AccountDialogScene.Mode.REGISTER ? "注册成功，请返回登录" : "密码修改成功")
                    : "提交失败，请检查输入或账号密码", Toast.LENGTH_SHORT).show();
        }
        if (success && accountDialogMode == submittedMode) {
            accountDialogMode = null;
            focusedAccountField = -1;
            hideLoginKeyboard();
        }
        refreshLoginCommands();
    }

    private boolean focusRegistrationField(int index) {
        focusedAccountField = index;
        refreshLoginCommands();
        requestLoginKeyboard();
        return false;
    }

    private boolean blank(int index) {
        return registerFields[index] == null || registerFields[index].trim().isEmpty();
    }

    private void rebuildCharacterCommands() {
        if (characterScene == null) return;
        try {
            loginCommands = characterScene.buildCommands();
        } catch (IOException | RuntimeException failure) {
            loadError = "角色选择界面刷新失败：" + failure.getMessage();
        }
    }

    private void rebuildServerCommands() {
        if (serverScene == null) return;
        try {
            loginCommands = serverScene.buildCommands();
        } catch (IOException | RuntimeException failure) {
            loadError = "区服选择界面刷新失败：" + failure.getMessage();
        }
    }

    private void refreshLoginCommands() {
        try {
            List<SceneRenderer.DrawCommand> commands = new java.util.ArrayList<>(
                    new Mir2LoginScene(assets::readFrame).buildCommands(loginAccount, loginPassword));
            if (accountDialogMode != null) commands.addAll(buildAccountDialog().buildCommands());
            loginCommands = Collections.unmodifiableList(commands);
            loadError = null;
        } catch (IOException error) {
            loadError = "登录素材加载失败：" + error.getMessage();
        }
        invalidate();
    }

    private void refreshCharacterCommands() {
        rebuildCharacterCommands();
        invalidate();
    }

    private void handleWorldTouch(float logicalX, float logicalY, int action, int pointerId) {
        try {
            if (action == MotionEvent.ACTION_DOWN) {
                if (Mir2TouchZones.isRunToggle(logicalX, logicalY)) {
                    worldScene.toggleRunMode();
                    invalidate();
                    return;
                }
                if (Mir2TouchZones.isBagButton(logicalX, logicalY)) {
                    showWorldBagDialog();
                    return;
                }
                if (Mir2TouchZones.isInteractButton(logicalX, logicalY)) {
                    performWorldInteraction();
                    return;
                }
                if (Mir2TouchZones.isSkillButton(logicalX, logicalY)) {
                    performWorldSkill();
                    return;
                }
                if (Mir2TouchZones.isAttackButton(logicalX, logicalY)) {
                    performWorldAttack();
                    return;
                }
                float dx = logicalX - 78f;
                float dy = logicalY - 390f;
                if (Math.hypot((double) dx, (double) dy) <= 60.0) {
                    joystickActive = true;
                    activeJoystickPointerId = pointerId;
                    lastMovementTick = 0;
                    worldScene.setJoystickVector(dx, dy);
                    moveFromJoystick(dx, dy);
                } else {
                    com.mir2.android.engine.CameraSystem.Point worldPoint =
                            worldScene.camera().logicalToWorld(logicalX, logicalY);
                    worldScene.selectMonsterAtWorld(worldPoint.x, worldPoint.y, 1);
                }
            } else if (action == MotionEvent.ACTION_MOVE && joystickActive) {
                float dx = logicalX - 78f;
                float dy = logicalY - 390f;
                worldScene.setJoystickVector(dx, dy);
                moveFromJoystick(dx, dy);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                stopJoystick();
            }
            invalidate();
        } catch (IOException | RuntimeException error) {
            loadError = "人物移动失败：" + error.getMessage();
            stopJoystick();
            invalidate();
        }
    }

    private void performWorldAttack() {
        final Mir2WorldScene scene = worldScene;
        if (scene == null) return;
        stopJoystick();
        final int direction = scene.attackDirection();
        executeSessionCommand(
                () -> scene.attack(com.mir2.android.engine.Mir2LocalProtocolServer.CM_HIT,
                        direction, session),
                (accepted, failure) -> {
                    if (worldScene != scene) return;
                    if (failure != null) {
                        loadError = "攻击动作失败：" + failure.getMessage();
                    } else if (Boolean.TRUE.equals(accepted)) {
                        playOriginalSound(50); // Delphi SoundUtil: sHitShort.
                    }
                });
    }

    private void performWorldSkill() {
        if (worldScene == null) return;
        if (session.hasRemoteWorldEventStream()) {
            try {
            List<com.mir2.android.engine.Mir2LearnedMagicDecoder.Magic> available = learnedMagics;
            if (available.isEmpty()) {
                Toast.makeText(getContext(), "服务器尚未下发已学习的魔法列表", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] labels = new String[available.size()];
            for (int i = 0; i < available.size(); i++) {
                com.mir2.android.engine.Mir2LearnedMagicDecoder.Magic magic = available.get(i);
                labels[i] = magic.name + "  Lv." + magic.level;
            }
            new android.app.AlertDialog.Builder(getContext())
                    .setTitle("选择技能")
                    .setItems(labels, (dialog, which) -> {
                        if (which >= 0 && which < available.size()) {
                            castRemoteMagic(available.get(which));
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            } catch (RuntimeException error) {
                loadError = "读取服务器魔法列表失败：" + error.getMessage();
                invalidate();
            }
            return;
        }
        try {
            int target = worldScene.combatWorld().selectedMonsterId();
            if (target <= 0) target = worldScene.combatWorld().nearestMonsterId(5);
            boolean cast = target >= 0
                    ? worldScene.castMockSkill(com.mir2.android.engine.Mir2CombatWorld.SKILL_FIREBALL,
                            target, SystemClock.uptimeMillis())
                    : worldScene.castMockSkill(com.mir2.android.engine.Mir2CombatWorld.SKILL_HEAL,
                            0, SystemClock.uptimeMillis());
            if (!cast) {
                Toast.makeText(getContext(), "技能暂不可用：检查魔法值、目标距离或冷却", Toast.LENGTH_SHORT).show();
            } else {
                worldScene.beginSpell();
            }
        } catch (IOException | RuntimeException error) {
            loadError = "技能释放失败：" + error.getMessage();
        }
        invalidate();
    }

    private void castRemoteMagic(com.mir2.android.engine.Mir2LearnedMagicDecoder.Magic magic) {
        final Mir2WorldScene scene = worldScene;
        if (scene == null || magic == null) return;
        try {
            int targetId = scene.combatWorld().selectedMonsterId();
            if (targetId <= 0) targetId = scene.combatWorld().nearestMonsterId(5);
            int targetX, targetY;
            if (targetId > 0) {
                com.mir2.android.engine.Mir2CombatWorld.Actor target =
                        scene.combatWorld().monster(targetId);
                if (target == null || !target.alive) {
                    Toast.makeText(getContext(), "没有有效的施法目标", Toast.LENGTH_SHORT).show();
                    return;
                }
                targetX = target.tileX;
                targetY = target.tileY;
            } else {
                com.mir2.android.engine.Mir2CombatWorld.PlayerState player =
                        scene.combatWorld().player();
                targetX = player.tileX;
                targetY = player.tileY;
            }
            final int x = targetX, y = targetY;
            executeSessionCommand(() -> {
                session.castSpell(magic.id, x, y);
                return Boolean.TRUE;
            }, (sent, failure) -> {
                if (worldScene != scene) return;
                if (failure != null) {
                    loadError = "施法请求失败：" + failure.getMessage();
                } else if (Boolean.TRUE.equals(sent)) {
                    Toast.makeText(getContext(), "已发送 " + magic.name + "，等待服务器效果事件",
                            Toast.LENGTH_SHORT).show();
                }
            });
        } catch (IOException | RuntimeException error) {
            loadError = "施法目标读取失败：" + error.getMessage();
            invalidate();
        }
    }

    private void performWorldInteraction() {
        final Mir2WorldScene scene = worldScene;
        if (scene == null) return;
        // Remote drops and NPCs remain server-owned; send one-way commands off the UI thread.
        if (session.hasRemoteWorldEventStream()) {
            try {
                if (scene.combatWorld().nearestItemId(1) >= 0) {
                    executeSessionCommand(() -> {
                        session.pickup();
                        return Boolean.TRUE;
                    }, (sent, failure) -> {
                        if (worldScene != scene) return;
                        if (failure != null) {
                            loadError = "拾取请求失败：" + failure.getMessage();
                        } else if (Boolean.TRUE.equals(sent)) {
                            Toast.makeText(getContext(), "拾取请求已发送，等待服务器确认",
                                    Toast.LENGTH_SHORT).show();
                            requestRemoteBagSync();
                        }
                        invalidate();
                    });
                } else {
                    int npcId = scene.combatWorld().nearestNpcId(2);
                    if (npcId >= 0) {
                        executeSessionCommand(() -> {
                            session.clickNpc(npcId);
                            return Boolean.TRUE;
                        }, (sent, failure) -> {
                            if (worldScene != scene) return;
                            if (failure != null) {
                                loadError = "NPC 交互请求失败：" + failure.getMessage();
                            } else if (Boolean.TRUE.equals(sent)) {
                                Toast.makeText(getContext(), "商人交互请求已发送，等待服务器对话",
                                        Toast.LENGTH_SHORT).show();
                            }
                            invalidate();
                        });
                    } else {
                        com.mir2.android.engine.Mir2WorldScene.DoorState door =
                                scene.nearestServerDoor(2);
                        if (door != null) {
                            scene.noteDoorOpenRequest(door);
                            executeSessionCommand(() -> {
                                session.openDoor(door.id, door.tileX, door.tileY);
                                return Boolean.TRUE;
                            }, (sent, failure) -> {
                                if (worldScene != scene) return;
                                if (failure != null) loadError = "开门请求失败：" + failure.getMessage();
                                else Toast.makeText(getContext(), "开门请求已发送",
                                        Toast.LENGTH_SHORT).show();
                                invalidate();
                            });
                        } else {
                            Toast.makeText(getContext(), "附近没有可交互目标", Toast.LENGTH_SHORT).show();
                        }
                    }
                }
            } catch (IOException | RuntimeException error) {
                loadError = "读取交互目标失败：" + error.getMessage();
            }
            invalidate();
            return;
        }
        try {
            int item = scene.combatWorld().nearestItemId(1);
            if (item >= 0 && scene.pickupGroundItem(item)) {
                Toast.makeText(getContext(), "已拾取物品", Toast.LENGTH_SHORT).show();
            } else {
                int npcId = scene.combatWorld().nearestNpcId(2);
                com.mir2.android.engine.Mir2CombatWorld.Npc npc =
                        npcId < 0 ? null : scene.talkToNpc(npcId);
                Toast.makeText(getContext(), npc == null ? "附近没有可交互目标" : npc.greeting,
                        Toast.LENGTH_SHORT).show();
            }
        } catch (IOException | RuntimeException error) {
            loadError = "交互失败：" + error.getMessage();
        }
        invalidate();
    }

    /** Called by the host Activity when Android backgrounds or pauses the game. */
    public synchronized void pauseInput() {
        if (worldScene != null) stopJoystick();
        if (merchantDialog != null) {
            merchantDialog.dismiss();
            merchantDialog = null;
        }
        invalidate();
    }

    private void stopJoystick() {
        joystickActive = false;
        activeJoystickPointerId = MotionEvent.INVALID_POINTER_ID;
        joystickDirection = -1;
        if (worldScene != null) {
            worldScene.setJoystickVector(0f, 0f);
            worldScene.stop();
        }
    }

    private void moveFromJoystick(float dx, float dy) throws IOException {
        if (Math.hypot((double) dx, (double) dy) < 10.0) {
            joystickDirection = -1;
            worldScene.setJoystickVector(0f, 0f);
            worldScene.stop();
            return;
        }
        double angle = Math.atan2(dx, -dy);
        if (angle < 0) angle += Math.PI * 2;
        joystickDirection = ((int) Math.floor(angle / (Math.PI / 4.0) + 0.5)) & 7;
    }

    private synchronized void closeWorldScene() {
        stopWorldEventPump();
        resetJoystickState();
        if (worldScene != null) {
            // SM_WALK/SM_RUN responses have advanced the session's local gate.
            // Keep the last confirmed tile/direction so a temporary Android
            // detach does not respawn the character at the original login tile.
            if (session != null && session.stage() == Mir2MockLoginSession.Stage.WORLD) {
                try {
                    session.rememberWorldPosition(worldScene.playerTileX(),
                            worldScene.playerTileY(), worldScene.playerDirection());
                } catch (RuntimeException ignored) {
                    // Resource teardown must continue even if a snapshot is invalid.
                }
            }
            try { worldScene.close(); } catch (IOException ignored) { }
            worldScene = null;
        }
    }

    private void resetJoystickState() {
        joystickActive = false;
        activeJoystickPointerId = MotionEvent.INVALID_POINTER_ID;
        joystickDirection = -1;
        lastMovementTick = 0;
        if (worldScene != null) worldScene.setJoystickVector(0f, 0f);
    }

    private synchronized void closeAssets() {
        if (assets != null) {
            try { assets.close(); } catch (IOException ignored) { }
            assets = null;
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (worldScene != null) {
            try {
                savedCombatWorld = worldScene.combatWorld();
                savedRunMode = worldScene.isRunMode();
            } catch (IOException ignored) {
                savedCombatWorld = null;
                savedRunMode = false;
            }
        }
        closeWorldScene();
        closeAssets();
        if (frameCache != null) frameCache.close();
        super.onDetachedFromWindow();
    }
}
