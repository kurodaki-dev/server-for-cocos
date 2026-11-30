  // ================================================================ COMPLETIONS & SNIPPETS
  // Cocos2d-x 4.0 API used by the autocompleter (class -> common members).
  const COCOS_API = {
    Director: ['getInstance()', 'getVisibleSize()', 'getVisibleOrigin()', 'getWinSize()', 'runWithScene(scene)', 'replaceScene(scene)',
      'pushScene(scene)', 'popScene()', 'getRunningScene()', 'pause()', 'resume()', 'end()', 'setDisplayStats(true)',
      'setAnimationInterval(1.0f / 60)', 'getScheduler()', 'getActionManager()', 'getEventDispatcher()', 'getOpenGLView()', 'getTextureCache()'],
    Node: ['create()', 'addChild(child)', 'addChild(child, zOrder)', 'addChild(child, zOrder, "name")', 'removeFromParent()', 'removeChild(child)',
      'removeAllChildren()', 'getChildByName("name")', 'setPosition(Vec2(x, y))', 'getPosition()', 'setPositionX(x)', 'setPositionY(y)',
      'setScale(1.0f)', 'setRotation(0.0f)', 'setAnchorPoint(Vec2(0.5f, 0.5f))', 'setContentSize(Size(w, h))', 'getContentSize()',
      'setVisible(true)', 'isVisible()', 'setOpacity(255)', 'setColor(Color3B::WHITE)', 'setLocalZOrder(z)', 'setName("name")',
      'runAction(action)', 'stopAllActions()', 'stopAction(action)', 'scheduleUpdate()', 'unscheduleUpdate()',
      'schedule(CC_SCHEDULE_SELECTOR(Class::method), 1.0f)', 'scheduleOnce([](float) {}, 1.0f, "key")', 'unschedule("key")',
      'getBoundingBox()', 'convertToNodeSpace(pt)', 'convertToWorldSpace(pt)', 'setPhysicsBody(body)', 'getPhysicsBody()',
      'setTag(tag)', 'getParent()', 'getChildren()', 'setCameraMask(mask)'],
    Scene: ['create()', 'createWithPhysics()', 'init()', 'initWithPhysics()', 'getPhysicsWorld()', 'getDefaultCamera()'],
    Sprite: ['create("image.png")', 'createWithSpriteFrameName("frame.png")', 'createWithTexture(texture)', 'setTexture("image.png")',
      'setSpriteFrame(frame)', 'setFlippedX(true)', 'setFlippedY(true)', 'setTextureRect(Rect(x, y, w, h))', 'setBlendFunc(blend)'],
    Label: ['createWithSystemFont("text", "sans-serif", 32)', 'createWithTTF("text", "fonts/font.ttf", 32)', 'createWithBMFont("fonts/font.fnt", "text")',
      'setString("text")', 'getString()', 'setTextColor(Color4B::WHITE)', 'enableOutline(Color4B::BLACK, 2)', 'enableShadow()', 'enableGlow(Color4B::YELLOW)',
      'setAlignment(TextHAlignment::CENTER)', 'setMaxLineWidth(400)', 'setSystemFontSize(32)'],
    DrawNode: ['create()', 'drawSolidRect(origin, dest, color)', 'drawRect(origin, dest, color)', 'drawSolidCircle(center, radius, 0, 48, color)',
      'drawCircle(center, radius, 0, 48, false, color)', 'drawLine(from, to, color)', 'drawSegment(from, to, radius, color)', 'drawDot(pos, radius, color)',
      'drawSolidPoly(points, count, color)', 'drawPolygon(points, count, fill, border, borderColor)', 'clear()'],
    LayerColor: ['create(Color4B(0, 0, 0, 255))', 'create(color, width, height)', 'changeWidthAndHeight(w, h)'],
    Layer: ['create()'],
    Menu: ['create(item, nullptr)', 'createWithArray(items)', 'alignItemsVertically()', 'alignItemsHorizontally()', 'alignItemsVerticallyWithPadding(20)'],
    MenuItemLabel: ['create(label, [](Ref*) {})'],
    MenuItemImage: ['create("normal.png", "selected.png", [](Ref*) {})'],
    MoveTo: ['create(duration, Vec2(x, y))'], MoveBy: ['create(duration, Vec2(dx, dy))'],
    RotateTo: ['create(duration, angle)'], RotateBy: ['create(duration, angle)'],
    ScaleTo: ['create(duration, scale)'], ScaleBy: ['create(duration, scale)'],
    FadeIn: ['create(duration)'], FadeOut: ['create(duration)'], FadeTo: ['create(duration, opacity)'],
    TintTo: ['create(duration, r, g, b)'], JumpTo: ['create(duration, pos, height, jumps)'], JumpBy: ['create(duration, delta, height, jumps)'],
    Blink: ['create(duration, times)'], DelayTime: ['create(seconds)'],
    Sequence: ['create(action1, action2, nullptr)'], Spawn: ['create(action1, action2, nullptr)'],
    RepeatForever: ['create(action)'], Repeat: ['create(action, times)'],
    CallFunc: ['create([]() {})'], RemoveSelf: ['create()'],
    EaseIn: ['create(action, 2.0f)'], EaseOut: ['create(action, 2.0f)'], EaseInOut: ['create(action, 2.0f)'],
    EaseBackOut: ['create(action)'], EaseBounceOut: ['create(action)'], EaseElasticOut: ['create(action)'], EaseSineInOut: ['create(action)'],
    Animation: ['createWithSpriteFrames(frames, 0.1f)', 'create()', 'addSpriteFrameWithFile("frame.png")', 'setDelayPerUnit(0.1f)', 'setLoops(-1)'],
    Animate: ['create(animation)'],
    SpriteFrameCache: ['getInstance()', 'addSpriteFramesWithFile("sheet.plist")', 'getSpriteFrameByName("frame.png")'],
    EventListenerTouchOneByOne: ['create()', 'onTouchBegan = [](Touch* t, Event* e) { return true; }', 'onTouchMoved = [](Touch* t, Event* e) {}',
      'onTouchEnded = [](Touch* t, Event* e) {}', 'setSwallowTouches(true)'],
    EventListenerTouchAllAtOnce: ['create()', 'onTouchesBegan = [](const std::vector<Touch*>& touches, Event* e) {}'],
    EventListenerKeyboard: ['create()', 'onKeyPressed = [](EventKeyboard::KeyCode code, Event* e) {}', 'onKeyReleased = [](EventKeyboard::KeyCode code, Event* e) {}'],
    EventListenerPhysicsContact: ['create()', 'onContactBegin = [](PhysicsContact& c) { return true; }'],
    EventListenerAcceleration: ['create([](Acceleration* acc, Event* e) {})'],
    Touch: ['getLocation()', 'getPreviousLocation()', 'getDelta()', 'getStartLocation()', 'getID()'],
    PhysicsBody: ['createBox(Size(w, h))', 'createCircle(radius)', 'createEdgeBox(size)', 'createEdgeSegment(a, b)', 'createPolygon(points, count)',
      'setDynamic(false)', 'setGravityEnable(false)', 'setVelocity(Vec2(x, y))', 'applyImpulse(Vec2(x, y))', 'applyForce(Vec2(x, y))',
      'setAngularVelocity(w)', 'setRotationEnable(false)', 'setCategoryBitmask(0x01)', 'setCollisionBitmask(0x02)', 'setContactTestBitmask(0xFFFFFFFF)', 'setMass(1.0f)'],
    PhysicsWorld: ['setGravity(Vec2(0, -980))', 'setDebugDrawMask(PhysicsWorld::DEBUGDRAW_ALL)', 'setSpeed(1.0f)'],
    PhysicsMaterial: ['PhysicsMaterial(density, restitution, friction)'],
    AudioEngine: ['play2d("sound.mp3")', 'play2d("music.mp3", true, 0.5f)', 'stop(id)', 'stopAll()', 'pause(id)', 'resume(id)', 'setVolume(id, 1.0f)', 'preload("sound.mp3")', 'uncacheAll()'],
    UserDefault: ['getInstance()', 'setIntegerForKey("key", 1)', 'getIntegerForKey("key", 0)', 'setStringForKey("key", "v")', 'getStringForKey("key")',
      'setBoolForKey("key", true)', 'getBoolForKey("key", false)', 'setFloatForKey("key", 1.0f)', 'flush()'],
    FileUtils: ['getInstance()', 'getStringFromFile("data.json")', 'isFileExist("file")', 'getWritablePath()', 'fullPathForFilename("file")', 'writeStringToFile(str, path)'],
    RandomHelper: ['random_int(min, max)', 'random_real(min, max)'],
    StringUtils: ['format("Score: %d", score)', 'toString(value)'],
    Vec2: ['Vec2(x, y)', 'ZERO', 'distance(other)', 'getNormalized()', 'length()', 'getAngle()', 'rotate(point, angle)', 'lerp(target, alpha)'],
    Size: ['Size(w, h)', 'width', 'height', 'ZERO'],
    Rect: ['Rect(x, y, w, h)', 'containsPoint(pt)', 'intersectsRect(other)', 'getMidX()', 'getMidY()', 'getMaxX()', 'getMaxY()'],
    Color3B: ['WHITE', 'BLACK', 'RED', 'GREEN', 'BLUE', 'YELLOW', 'ORANGE', 'GRAY', 'MAGENTA'],
    Color4B: ['Color4B(r, g, b, a)', 'WHITE', 'BLACK', 'RED', 'GREEN', 'BLUE', 'YELLOW'],
    Color4F: ['Color4F(r, g, b, a)', 'WHITE', 'BLACK', 'RED', 'GREEN', 'BLUE', 'YELLOW'],
    TransitionFade: ['create(0.5f, scene)'], TransitionSlideInR: ['create(0.5f, scene)'], TransitionCrossFade: ['create(0.5f, scene)'],
    ParticleSystemQuad: ['create("particle.plist")'], ParticleExplosion: ['create()'], ParticleFire: ['create()'], ParticleSnow: ['create()'], ParticleRain: ['create()'],
    TMXTiledMap: ['create("map.tmx")', 'getLayer("layer")', 'getObjectGroup("objects")', 'getTileSize()', 'getMapSize()'],
    Camera: ['create()', 'createOrthographic(w, h, near, far)', 'setPosition3D(Vec3(x, y, z))', 'lookAt(Vec3(x, y, z))'],
    'ui::Button': ['create("normal.png", "pressed.png")', 'setTitleText("Play")', 'setTitleFontSize(32)', 'addClickEventListener([](Ref*) {})'],
    'ui::Text': ['create("text", "sans-serif", 32)', 'setString("text")'],
    'ui::Slider': ['create()', 'loadBarTexture("bar.png")', 'loadProgressBarTexture("progress.png")', 'setPercent(50)'],
    'ui::LoadingBar': ['create("bar.png")', 'setPercent(50)'],
    'ui::TextField': ['create("placeholder", "sans-serif", 30)', 'getString()'],
    'ui::ScrollView': ['create()', 'setDirection(ui::ScrollView::Direction::VERTICAL)', 'setInnerContainerSize(size)'],
  };

  const MACROS = ['USING_NS_CC', 'CREATE_FUNC(ClassName)', 'CC_SCHEDULE_SELECTOR(ClassName::method)', 'CC_CALLBACK_1(ClassName::method, this)',
    'CC_CALLBACK_2(ClassName::method, this)', 'CC_SAFE_DELETE(ptr)', 'CC_SAFE_RETAIN(ptr)', 'CC_SAFE_RELEASE(ptr)', 'CCLOG("value %d", value)',
    'CC_RADIANS_TO_DEGREES(r)', 'CC_DEGREES_TO_RADIANS(d)', 'CC_PLATFORM_ANDROID', 'CC_TARGET_PLATFORM'];

  const SNIPPETS = `snippet ccscene
	#pragma once

	#include "cocos2d.h"

	class \${1:MyScene} : public cocos2d::Scene {
	public:
	    static cocos2d::Scene* createScene() { return \${1}::create(); }
	    bool init() override;
	    CREATE_FUNC(\${1});
	};
snippet ccinit
	bool \${1:MyScene}::init() {
	    if (!\${2:Scene}::init()) return false;
	    auto size = Director::getInstance()->getVisibleSize();
	    auto origin = Director::getInstance()->getVisibleOrigin();
	    \${0}
	    return true;
	}
snippet cctouch
	auto listener = EventListenerTouchOneByOne::create();
	listener->onTouchBegan = [this](Touch* touch, Event* event) {
	    Vec2 p = touch->getLocation();
	    \${0}
	    return true;
	};
	_eventDispatcher->addEventListenerWithSceneGraphPriority(listener, this);
snippet cckeys
	auto keys = EventListenerKeyboard::create();
	keys->onKeyPressed = [this](EventKeyboard::KeyCode code, Event*) {
	    if (code == EventKeyboard::KeyCode::KEY_BACK) Director::getInstance()->end();
	    \${0}
	};
	_eventDispatcher->addEventListenerWithSceneGraphPriority(keys, this);
snippet ccsprite
	auto \${1:sprite} = Sprite::create("\${2:image.png}");
	\${1}->setPosition(Vec2(origin.x + size.width / 2, origin.y + size.height / 2));
	addChild(\${1});
snippet cclabel
	auto \${1:label} = Label::createWithSystemFont("\${2:Text}", "sans-serif", \${3:32});
	\${1}->setPosition(Vec2(origin.x + size.width / 2, origin.y + size.height / 2));
	addChild(\${1});
snippet ccupdate
	void \${1:MyScene}::update(float dt) {
	    \${0}
	}
snippet ccseq
	\${1:node}->runAction(Sequence::create(
	    \${2:MoveBy::create(0.5f, Vec2(100, 0))},
	    CallFunc::create([=]() { \${0} }),
	    nullptr));
snippet ccschedule
	scheduleOnce([this](float) {
	    \${0}
	}, \${1:1.0f}, "\${2:key}");
snippet ccphysics
	auto body = PhysicsBody::createBox(\${1:node}->getContentSize(), PhysicsMaterial(1.0f, 0.2f, 0.6f));
	body->setContactTestBitmask(0xFFFFFFFF);
	\${1}->setPhysicsBody(body);
snippet cccontact
	auto contact = EventListenerPhysicsContact::create();
	contact->onContactBegin = [this](PhysicsContact& c) {
	    auto a = c.getShapeA()->getBody()->getNode();
	    auto b = c.getShapeB()->getBody()->getNode();
	    \${0}
	    return true;
	};
	_eventDispatcher->addEventListenerWithSceneGraphPriority(contact, this);
snippet ccsound
	AudioEngine::play2d("\${1:sound.mp3}", \${2:false}, \${3:1.0f});
snippet ccsave
	UserDefault::getInstance()->setIntegerForKey("\${1:best}", \${2:score});
	UserDefault::getInstance()->flush();
snippet ccbutton
	auto \${1:button} = MenuItemLabel::create(Label::createWithSystemFont("\${2:Play}", "sans-serif", 40), [this](Ref*) {
	    \${0}
	});
	auto menu = Menu::create(\${1}, nullptr);
	menu->setPosition(Vec2(origin.x + size.width / 2, origin.y + size.height / 2));
	addChild(menu);
snippet ccmain
	#include <iostream>

	int main() {
	    \${0:std::cout << "Hello, world!" << std::endl;}
	    return 0;
	}
`;

  const Completions = {
    completer: null,
    install() {
      const editor = editorManager.editor;
      const flat = [];
      for (const [cls, members] of Object.entries(COCOS_API)) {
        flat.push({ caption: cls, value: cls, meta: 'cocos2d class', score: 900 });
        for (const m of members) {
          flat.push({ caption: `${cls}::${m}`, value: `${cls}::${m.replace(/\(.*\)$/, '(')}`, meta: 'cocos2d', score: 800 });
          flat.push({ caption: m, value: m.replace(/\(.*\)$/, '('), meta: cls, score: 500 });
        }
      }
      MACROS.forEach((m) => flat.push({ caption: m, value: m.replace(/\(.*\)$/, '('), meta: 'cocos2d macro', score: 850 }));
      this.completer = {
        id: 'cocos2dx-studio',
        getCompletions(ed, session, pos, prefix, cb) {
          const mode = session.getMode && session.getMode().$id;
          if (mode && !/c_cpp/.test(mode)) return cb(null, []);
          if (!prefix || prefix.length < 2) return cb(null, []);
          const p = prefix.toLowerCase();
          cb(null, flat.filter((c) => c.caption.toLowerCase().includes(p)).slice(0, 200));
        },
      };
      try {
        if (editor.completers) editor.completers.push(this.completer);
        else {
          const lt = ace.require('ace/ext/language_tools');
          lt.addCompleter(this.completer);
        }
      } catch (e) { console.warn('cocos completer', e); }
      try {
        const sm = ace.require('ace/snippets').snippetManager;
        const parsed = sm.parseSnippetFile(SNIPPETS);
        sm.register(parsed, 'c_cpp');
        this.snippets = parsed;
      } catch (e) { console.warn('cocos snippets', e); }
    },
    uninstall() {
      try {
        const ed = editorManager.editor;
        if (ed.completers) ed.completers = ed.completers.filter((c) => c !== this.completer);
      } catch (_) {}
      try { if (this.snippets) ace.require('ace/snippets').snippetManager.unregister(this.snippets, 'c_cpp'); } catch (_) {}
    },
    snippetNames() { return (SNIPPETS.match(/^snippet (\S+)/gm) || []).map((s) => s.slice(8)); },
    insertSnippet(name) {
      try {
        const sm = ace.require('ace/snippets').snippetManager;
        const block = SNIPPETS.split(/^snippet /m).find((b) => b.startsWith(name + '\n'));
        if (!block) return;
        const body = block.split('\n').slice(1).map((l) => l.replace(/^\t/, '')).join('\n');
        sm.insertSnippet(editorManager.editor, body);
      } catch (e) { toast('Could not insert snippet: ' + e.message); }
    },
  };
