  // ================================================================ TEMPLATES
  const APP_DELEGATE_H = `#pragma once

#include "cocos2d.h"

/** Entry point of the game: creates the window (GLView) and the first scene. */
class AppDelegate : private cocos2d::Application {
public:
    AppDelegate();
    ~AppDelegate() override;

    void initGLContextAttrs() override;
    bool applicationDidFinishLaunching() override;
    void applicationDidEnterBackground() override;
    void applicationWillEnterForeground() override;
};
`;

  const appDelegateCpp = (title, w, h, firstScene, header) => `#include "AppDelegate.h"
#include "${header}"

USING_NS_CC;

// Your game is designed for this size; it is scaled to fit every screen.
static const Size designResolutionSize(${w}, ${h});

AppDelegate::AppDelegate() {}
AppDelegate::~AppDelegate() {}

void AppDelegate::initGLContextAttrs() {
    // red, green, blue, alpha, depth, stencil, multisamples
    GLContextAttrs attrs = {8, 8, 8, 8, 24, 8, 0};
    GLView::setGLContextAttrs(attrs);
}

bool AppDelegate::applicationDidFinishLaunching() {
    auto director = Director::getInstance();
    auto glview = director->getOpenGLView();
    if (!glview) {
        glview = GLViewImpl::create("${title.replace(/"/g, '\\"')}");
        director->setOpenGLView(glview);
    }
    director->setAnimationInterval(1.0f / 60);
    // director->setDisplayStats(true);  // uncomment to show FPS
    glview->setDesignResolutionSize(designResolutionSize.width, designResolutionSize.height,
                                    ResolutionPolicy::SHOW_ALL);
    director->runWithScene(${firstScene}::createScene());
    return true;
}

void AppDelegate::applicationDidEnterBackground() {
    Director::getInstance()->stopAnimation();
}

void AppDelegate::applicationWillEnterForeground() {
    Director::getInstance()->startAnimation();
}
`;

  const sceneHeader = (cls, members) => `#pragma once

#include "cocos2d.h"

class ${cls} : public cocos2d::Scene {
public:
    static cocos2d::Scene* createScene();
    bool init() override;
    CREATE_FUNC(${cls});
${members ? '\nprivate:\n' + members : ''}};
`;

  const TEMPLATES = {
    hello: {
      label: 'Hello World – spinning square, labels, touch',
      scene: 'HelloWorld',
      files: () => ({
        'Classes/HelloWorldScene.h': sceneHeader('HelloWorld', '    cocos2d::Label* _counter = nullptr;\n    int _taps = 0;\n'),
        'Classes/HelloWorldScene.cpp': `#include "HelloWorldScene.h"

USING_NS_CC;

Scene* HelloWorld::createScene() {
    return HelloWorld::create();
}

bool HelloWorld::init() {
    if (!Scene::init()) return false;

    const auto size = Director::getInstance()->getVisibleSize();
    const auto origin = Director::getInstance()->getVisibleOrigin();
    const Vec2 center(origin.x + size.width / 2, origin.y + size.height / 2);

    addChild(LayerColor::create(Color4B(24, 26, 38, 255)));

    // A square drawn by code: no image needed
    auto box = DrawNode::create();
    box->drawSolidRect(Vec2(-60, -60), Vec2(60, 60), Color4F(0.27f, 0.78f, 0.98f, 1.0f));
    box->setPosition(center + Vec2(0, 60));
    addChild(box);
    box->runAction(RepeatForever::create(RotateBy::create(3.0f, 360)));

    auto title = Label::createWithSystemFont("Hello Cocos2d-x!", "sans-serif", 48);
    title->setPosition(center + Vec2(0, -70));
    addChild(title);

    _counter = Label::createWithSystemFont("Tap anywhere", "sans-serif", 28);
    _counter->setTextColor(Color4B(180, 190, 210, 255));
    _counter->setPosition(center + Vec2(0, -130));
    addChild(_counter);

    auto touch = EventListenerTouchOneByOne::create();
    touch->onTouchBegan = [this, box](Touch*, Event*) {
        _taps++;
        _counter->setString(StringUtils::format("Taps: %d", _taps));
        box->runAction(Sequence::create(ScaleTo::create(0.08f, 1.2f), ScaleTo::create(0.12f, 1.0f), nullptr));
        return true;
    };
    _eventDispatcher->addEventListenerWithSceneGraphPriority(touch, this);
    return true;
}
`,
      }),
    },

    clicker: {
      label: 'Tap Game – score, timer, game over & restart',
      scene: 'GameScene',
      files: () => ({
        'Classes/GameScene.h': sceneHeader('GameScene',
          '    void moveTarget();\n    void tick(float dt);\n    void gameOver();\n\n' +
          '    cocos2d::DrawNode* _target = nullptr;\n    cocos2d::Label* _scoreLabel = nullptr;\n' +
          '    cocos2d::Label* _timeLabel = nullptr;\n    int _score = 0;\n    float _timeLeft = 30.0f;\n    bool _running = true;\n    float _radius = 70.0f;\n'),
        'Classes/GameScene.cpp': `#include "GameScene.h"

#include <algorithm>
#include <cmath>

USING_NS_CC;

Scene* GameScene::createScene() {
    return GameScene::create();
}

bool GameScene::init() {
    if (!Scene::init()) return false;
    const auto size = Director::getInstance()->getVisibleSize();
    const auto origin = Director::getInstance()->getVisibleOrigin();

    addChild(LayerColor::create(Color4B(18, 20, 30, 255)));

    _scoreLabel = Label::createWithSystemFont("Score: 0", "sans-serif", 34);
    _scoreLabel->setAnchorPoint(Vec2(0, 1));
    _scoreLabel->setPosition(origin + Vec2(24, size.height - 20));
    addChild(_scoreLabel, 10);

    _timeLabel = Label::createWithSystemFont("30", "sans-serif", 34);
    _timeLabel->setAnchorPoint(Vec2(1, 1));
    _timeLabel->setPosition(origin + Vec2(size.width - 24, size.height - 20));
    addChild(_timeLabel, 10);

    _target = DrawNode::create();
    _target->drawSolidCircle(Vec2::ZERO, _radius, 0, 48, Color4F(1.0f, 0.78f, 0.34f, 1.0f));
    _target->drawSolidCircle(Vec2::ZERO, _radius * 0.55f, 0, 48, Color4F(1.0f, 0.42f, 0.42f, 1.0f));
    addChild(_target);
    moveTarget();

    auto touch = EventListenerTouchOneByOne::create();
    touch->onTouchBegan = [this](Touch* t, Event*) {
        if (!_running) {
            Director::getInstance()->replaceScene(TransitionFade::create(0.4f, GameScene::createScene()));
            return true;
        }
        if (t->getLocation().distance(_target->getPosition()) <= _radius) {
            _score++;
            _scoreLabel->setString(StringUtils::format("Score: %d", _score));
            _radius = std::max(28.0f, _radius - 2.0f);
            _target->setScale(_radius / 70.0f);
            moveTarget();
        }
        return true;
    };
    _eventDispatcher->addEventListenerWithSceneGraphPriority(touch, this);

    schedule(CC_SCHEDULE_SELECTOR(GameScene::tick), 0.1f);
    return true;
}

void GameScene::moveTarget() {
    const auto size = Director::getInstance()->getVisibleSize();
    const auto origin = Director::getInstance()->getVisibleOrigin();
    const float m = _radius + 10;
    Vec2 p(origin.x + RandomHelper::random_real(m, size.width - m),
           origin.y + RandomHelper::random_real(m, size.height - m - 60));
    _target->stopAllActions();
    _target->runAction(EaseBackOut::create(MoveTo::create(0.25f, p)));
}

void GameScene::tick(float dt) {
    _timeLeft -= dt;
    _timeLabel->setString(StringUtils::format("%d", std::max(0, (int)std::ceil(_timeLeft))));
    if (_timeLeft <= 0) gameOver();
}

void GameScene::gameOver() {
    _running = false;
    unschedule(CC_SCHEDULE_SELECTOR(GameScene::tick));
    _target->setVisible(false);
    const auto size = Director::getInstance()->getVisibleSize();
    const auto origin = Director::getInstance()->getVisibleOrigin();
    auto label = Label::createWithSystemFont(
        StringUtils::format("Game over!\\nScore: %d\\n\\nTap to play again", _score), "sans-serif", 44);
    label->setAlignment(TextHAlignment::CENTER);
    label->setPosition(Vec2(origin.x + size.width / 2, origin.y + size.height / 2));
    addChild(label, 20);
}
`,
      }),
    },

    physics: {
      label: 'Physics Playground – gravity, bodies, collisions',
      scene: 'PhysicsScene',
      files: () => ({
        'Classes/PhysicsScene.h': sceneHeader('PhysicsScene', '    void spawnBox(const cocos2d::Vec2& at);\n'),
        'Classes/PhysicsScene.cpp': `#include "PhysicsScene.h"

USING_NS_CC;

Scene* PhysicsScene::createScene() {
    return PhysicsScene::create();
}

bool PhysicsScene::init() {
    if (!Scene::initWithPhysics()) return false;
    getPhysicsWorld()->setGravity(Vec2(0, -900));
    // getPhysicsWorld()->setDebugDrawMask(PhysicsWorld::DEBUGDRAW_ALL);  // show shapes

    const auto size = Director::getInstance()->getVisibleSize();
    const auto origin = Director::getInstance()->getVisibleOrigin();

    addChild(LayerColor::create(Color4B(20, 24, 34, 255)));

    // Walls around the screen
    auto walls = Node::create();
    walls->setPosition(Vec2(origin.x + size.width / 2, origin.y + size.height / 2));
    walls->setPhysicsBody(PhysicsBody::createEdgeBox(size, PhysicsMaterial(0.1f, 0.6f, 0.4f), 4));
    addChild(walls);

    auto hint = Label::createWithSystemFont("Tap to drop boxes", "sans-serif", 30);
    hint->setPosition(origin + Vec2(size.width / 2, size.height - 40));
    addChild(hint);

    auto touch = EventListenerTouchOneByOne::create();
    touch->onTouchBegan = [this](Touch* t, Event*) { spawnBox(t->getLocation()); return true; };
    _eventDispatcher->addEventListenerWithSceneGraphPriority(touch, this);
    return true;
}

void PhysicsScene::spawnBox(const Vec2& at) {
    const float s = RandomHelper::random_real(30.0f, 70.0f);
    auto box = DrawNode::create();
    Color4F color(RandomHelper::random_real(0.3f, 1.0f), RandomHelper::random_real(0.3f, 1.0f), 1.0f, 1.0f);
    box->drawSolidRect(Vec2(-s / 2, -s / 2), Vec2(s / 2, s / 2), color);
    box->setPosition(at);
    auto body = PhysicsBody::createBox(Size(s, s), PhysicsMaterial(1.0f, 0.3f, 0.6f));
    body->setAngularVelocity(RandomHelper::random_real(-3.0f, 3.0f));
    box->setPhysicsBody(body);
    addChild(box);
}
`,
      }),
    },

    empty: {
      label: 'Empty – a blank scene to start from scratch',
      scene: 'MainScene',
      files: () => ({
        'Classes/MainScene.h': sceneHeader('MainScene'),
        'Classes/MainScene.cpp': `#include "MainScene.h"

USING_NS_CC;

Scene* MainScene::createScene() {
    return MainScene::create();
}

bool MainScene::init() {
    if (!Scene::init()) return false;
    // Build your game here.
    return true;
}
`,
      }),
    },
  };

  const CLASS_KINDS = {
    scene: { base: 'cocos2d::Scene', label: 'Scene', extra: '    static cocos2d::Scene* createScene();\n', impl: (c) => `Scene* ${c}::createScene() {\n    return ${c}::create();\n}\n\n` },
    layer: { base: 'cocos2d::Layer', label: 'Layer', extra: '', impl: () => '' },
    node: { base: 'cocos2d::Node', label: 'Node (game object)', extra: '    void update(float dt) override;\n', impl: (c) => `void ${c}::update(float dt) {\n    // called every frame (scheduleUpdate() is called in init)\n}\n\n` },
    sprite: { base: 'cocos2d::Sprite', label: 'Sprite', extra: '', impl: () => '' },
  };

  function classFiles(name, kind) {
    const k = CLASS_KINDS[kind];
    const baseShort = k.base.replace('cocos2d::', '');
    const h = `#pragma once

#include "cocos2d.h"

class ${name} : public ${k.base} {
public:
${k.extra}    bool init() override;
    CREATE_FUNC(${name});
};
`;
    const cpp = `#include "${name}.h"

USING_NS_CC;

${k.impl(name)}bool ${name}::init() {
    if (!${baseShort}::init()) return false;
${kind === 'node' ? '    scheduleUpdate();\n' : ''}
    return true;
}
`;
    return { [`${name}.h`]: h, [`${name}.cpp`]: cpp };
  }

  function projectFiles(opts) {
    const t = TEMPLATES[opts.template] || TEMPLATES.hello;
    const landscape = !/portrait/i.test(opts.orientation);
    const [w, h] = landscape ? [960, 540] : [540, 960];
    const sceneFile = Object.keys(t.files()).find((f) => f.endsWith('.h')).replace('Classes/', '');
    const files = Object.assign({
      'cocos.json': JSON.stringify({
        name: opts.name,
        package: opts.package,
        orientation: opts.orientation,
        versionName: '1.0',
        versionCode: 1,
        buildType: 'release',
        abis: ['arm64-v8a'],
        minSdk: 19,
      }, null, 2) + '\n',
      'Classes/AppDelegate.h': APP_DELEGATE_H,
      'Classes/AppDelegate.cpp': appDelegateCpp(opts.name, w, h, t.scene, sceneFile),
      'Resources/README.txt': 'Put images, sounds, fonts and data here.\nLoad them by name, e.g. Sprite::create("player.png").\n',
      'README.md': `# ${opts.name}\n\nCocos2d-x 4.0 game made with **Cocos2d-x Studio** for Acode.\n\n` +
        '* Build & install: `Ctrl+Alt+B` (or the Cocos2d-x sidebar)\n* Game code: `Classes/`\n* Assets: `Resources/`\n* Settings: `cocos.json`\n',
      '.gitignore': 'build/\nproj.android/\n*.apk\n',
    }, t.files());
    return { files, open: `Classes/${sceneFile.replace('.h', '.cpp')}` };
  }
