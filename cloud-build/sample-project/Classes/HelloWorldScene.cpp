#include "HelloWorldScene.h"

USING_NS_CC;

Scene* HelloWorld::createScene() {
    return HelloWorld::create();
}

bool HelloWorld::init() {
    if (!Scene::init()) return false;

    const auto size = Director::getInstance()->getVisibleSize();
    const auto origin = Director::getInstance()->getVisibleOrigin();
    const Vec2 center(origin.x + size.width / 2, origin.y + size.height / 2);

    // Background
    addChild(LayerColor::create(Color4B(24, 26, 38, 255)));

    // A spinning square drawn with DrawNode (no image files needed)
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
    touch->onTouchBegan = [this, box](Touch* t, Event*) {
        _taps++;
        _counter->setString(StringUtils::format("Taps: %d", _taps));
        box->runAction(Sequence::create(ScaleTo::create(0.08f, 1.2f), ScaleTo::create(0.12f, 1.0f), nullptr));
        return true;
    };
    _eventDispatcher->addEventListenerWithSceneGraphPriority(touch, this);
    return true;
}
