// Optional 2x PNG export using the checkout's Playwright installation.
const fs=require('node:fs')
const {chromium}=require('../../../../../FE/node_modules/playwright-core')
async function render(){
  const browser=await chromium.launch({channel:'chrome',headless:true,args:['--disable-background-networking']})
  try{
    const page=await browser.newPage({viewport:{width:1200,height:660},deviceScaleFactor:2,offline:true})
    for(const name of ['outcomes','latency','paired']){
      await page.setContent('<style>body{margin:0}</style>'+fs.readFileSync(__dirname+'/'+name+'.svg','utf8'))
      const overflow=await page.evaluate(()=>Array.from(document.querySelectorAll('text')).filter(t=>{
        const b=t.getBBox();return b.x<0 || b.x+b.width>1200 || b.y+b.height>660
      }).map(t=>t.textContent))
      if(overflow.length) throw Error(overflow.join(', '))
      await page.screenshot({path:__dirname+'/'+name+'.png'})
    }
  }finally{await browser.close()}
}
render().catch(e=>{console.error(e);process.exitCode=1})
