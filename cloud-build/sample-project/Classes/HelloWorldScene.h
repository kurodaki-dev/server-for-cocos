#pragma once

#include "cocos2d.h"

class HelloWorld : public cocos2d::Scene {
public:
    static cocos2d::Scene* createScene();
    bool init() override;
    CREATE_FUNC(HelloWorld);

private:
    cocos2d::Label* _counter = nullptr;
    int _taps = 0;
};
