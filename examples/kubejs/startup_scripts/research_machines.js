// ResearchLib: サイエンスパック・研究所・研究台を追加するひな型(startup_scripts、反映は再起動)
// テクスチャは kubejs/assets/<名前空間>/textures/... に置いてください。

StartupEvents.registry('item', event => {
  // サイエンスパック: アイテムと同じ ID のパックも登録される。tier は研究所の maxPackTier と比べる段階
  event.create('mypack:alien_science_pack', 'research_lib:science_pack')
    .tier(3)
    .texture('mypack:item/alien_science_pack')
})

StartupEvents.registry('block', event => {
  // 研究所(電力で動く)
  event.create('mypack:advanced_lab', 'research_lib:lab')
    .moduleSlots(4)          // モジュール枠
    .maxPackTier(5)          // 受け付けるパックの段階の上限
    .powerUsage(40)          // 研究中の消費 FE/tick
    .powerCapacity(50000)    // 蓄えられる FE
    .redstoneFuel(20, 200)   // レッドストーン1個: 20 FE/tick を 200 tick
    .packSlots('generic', 6) // どのパックでも入るスロット6個('dedicated' ならパックごとに1つ)
    .texture('side', 'mypack:block/advanced_lab_side')
    .texture('front', 'mypack:block/advanced_lab_front')
    .texture('front_active', 'mypack:block/advanced_lab_front_on')
    .texture('top', 'mypack:block/advanced_lab_top')
    .gui(g => g
      .color('research_bar', 0xFF3FA0FF)
      .hide('help'))

  // 研究台(手で回す)。複数のパックを受け付けられる
  event.create('mypack:field_bench', 'research_lib:bench')
    .packs(['research_lib:primitive_pack', 'mypack:alien_science_pack'])
    .packSlots(['research_lib:primitive_pack', 'generic'])
    .texture('side', 'mypack:block/field_bench_side')
    .texture('front', 'mypack:block/field_bench_front')
})

// ResearchLib 自身の研究所・研究台の GUI を変える
ResearchLibEvents.modifyGui('research_lib:research_lab', g => g.color('research_bar', 0xFFE0A030))
