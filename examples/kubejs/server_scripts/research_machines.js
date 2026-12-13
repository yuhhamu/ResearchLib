// ResearchLib: 研究所・研究台・サイエンスパックを変える(server_scripts、/reload で反映)
// 指定した値だけが変わります。ResearchLib 自身のものにも使えます。
ResearchLibEvents.define(event => {
  event.lab('mypack:advanced_lab').moduleSlots(6)
  event.bench('research_lib:research_bench').packs(['research_lib:primitive_pack', 'research_lib:processed_pack'])
  event.sciencePack('mypack:alien_science_pack').tier(4)
  // ほかの MOD のアイテムをパックにする
  event.sciencePack('mypack:other_pack').item('minecraft:amethyst_shard').tier(2)
})
