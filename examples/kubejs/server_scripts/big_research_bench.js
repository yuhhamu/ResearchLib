// 大きな研究台のレシピ: 研究台2つ・本棚・ランタン・チェスト
ServerEvents.recipes(event => {
  event.shaped('rlsample:big_research_bench', [
    'LBL',
    'RCR'
  ], {
    L: 'minecraft:lantern',
    B: 'minecraft:bookshelf',
    R: 'research_lib:research_bench',
    C: 'minecraft:chest'
  })
})
