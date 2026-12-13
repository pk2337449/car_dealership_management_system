const {chromium} = require('playwright-core');
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true});
 try {
 const p=await browser.newPage();
 p.setDefaultTimeout(6000);
 p.on('response',r=>{if(r.url().includes('/api/')) console.log(r.status(),r.url())});
 await p.goto('http://127.0.0.1:15173',{waitUntil:'domcontentloaded'});
 await p.getByText('Login / Register').first().click();
 await p.fill('#auth-email','user@dealership.com');
 await p.fill('#auth-password','user123');
 await p.getByText('Log In',{exact:true}).first().click();
 await p.locator('[aria-label="View user profile"]').first().waitFor();
 await p.reload({waitUntil:'domcontentloaded'});
 await p.getByText('Purchase Vehicle',{exact:true}).first().click();
 for(let [key,val] of Object.entries({buyer_name:'Spring Demo',buyer_phone:'1234567890',delivery_address:'Test street',quantity:'2'})) await p.fill('#'+key,val);
 await p.getByText('Confirm Purchase').click();
 await p.locator('#buyer_name').waitFor({state:'hidden'});
 await p.locator('[aria-label="View user profile"]').first().click();
 await p.getByText('Purchase History (').first().click();
 await p.getByText('Spring Demo',{exact:true}).first().waitFor();
 await p.evaluate(()=>localStorage.clear());
 await p.reload({waitUntil:'domcontentloaded'});
 await p.getByText('Login / Register').first().click();
 await p.fill('#auth-email','admin@dealership.com');
 await p.fill('#auth-password','admin123');
 await p.getByText('Log In',{exact:true}).first().click();
 await p.locator('[title="Restock Inventory"]').first().click();
 const done=p.waitForResponse(r=>r.url().includes('/restock')&&r.request().method()==='POST');
 await p.getByText('Add Stock',{exact:true}).first().click();
 if((await done).status()!==200) throw Error('restock failed');
 console.log('PASS');
 } finally {await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
