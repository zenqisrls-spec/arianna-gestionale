<?php
declare(strict_types=1);
// Standalone TEST endpoint; no production tables or credentials used.
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
function reply(int $code,array $v): never { http_response_code($code); echo json_encode($v,JSON_UNESCAPED_UNICODE); exit; }
try {
 if (($_SERVER['REQUEST_METHOD']??'')!=='POST') reply(405,['error'=>'POST required']);
 $cfg=require dirname(__DIR__).'/private/arianna-gateway-test.php';
 if(!is_array($cfg)||!preg_match('/^[a-f0-9]{64}$/D',$cfg['device_token']??'')||!preg_match('/^[a-f0-9]{64}$/D',$cfg['admin_token']??'')||!preg_match('/^\+39[0-9]{8,11}$/D',$cfg['test_phone']??'')) reply(503,['error'=>'configuration invalid']);
 $auth=$_SERVER['HTTP_AUTHORIZATION']??'';
 $body=file_get_contents('php://input',false,null,0,8193);
 if(strlen($body)>8192)reply(413,['error'=>'body too large']);
 $j=json_decode($body,true,16,JSON_THROW_ON_ERROR);
 $op=$j['op']??'';
 $admin=in_array($op,['enqueue','status'],true);
 if(!hash_equals('Bearer '.$cfg[$admin?'admin_token':'device_token'],$auth))reply(401,['error'=>'unauthorized']);
 $dir=dirname(__DIR__).'/private';
 $file=$dir.'/arianna-gateway-test-state.json';
 $lock=fopen($dir.'/arianna-gateway-test.lock','c');
 if(!$lock||!flock($lock,LOCK_EX))reply(503,['error'=>'lock']);
 $s=is_file($file)?json_decode(file_get_contents($file),true,32,JSON_THROW_ON_ERROR):['jobs'=>[],'heartbeat'=>null];
 $now=time(); $out=['ok'=>true];
 if($op==='enqueue'){
   $msg=trim((string)($j['message']??''));$channel=$j['channel']??'sms';
   if(!in_array($channel,['sms','wa'],true)||$msg===''||strlen($msg)>480)reply(422,['error'=>'invalid message']);
   if(count($s['jobs'])>=100)reply(409,['error'=>'test limit reached']);
   $id=bin2hex(random_bytes(16));$s['jobs'][$id]=['id'=>$id,'channel'=>$channel,'phone'=>$cfg['test_phone'],'message'=>$msg,'state'=>'queued','created'=>$now];$out['id']=$id;
 }elseif($op==='poll'){
   $s['heartbeat']=$now;$out['job']=null;
   foreach($s['jobs'] as &$job){if($job['state']==='queued'){ $job['state']='claimed';$job['claimed']=$now;$out['job']=$job;break; }}unset($job);
 }elseif($op==='report'){
   $id=$j['id']??'';$state=$j['state']??'';
   if(!isset($s['jobs'][$id])||!in_array($state,['submitted','sent','failed','unknown','wa_ready'],true))reply(422,['error'=>'invalid report']);
   $old=$s['jobs'][$id]['state'];
   // Accept the new WhatsApp lifecycle without downgrading a terminal result.
   $channel=$s['jobs'][$id]['channel']??'sms';
   $allowed=[
     'claimed'=>['submitted','sent','failed','unknown','wa_ready'],
     'wa_ready'=>['submitted','sent','failed','unknown'],
     'submitted'=>['sent','failed','unknown'],
     'unknown'=>['sent','failed']
   ];
   $valid=($state===$old)||in_array($state,$allowed[$old]??[],true);
   if($channel!=='wa'&&$state==='wa_ready')$valid=false;
   if($valid){
     $s['jobs'][$id]['state']=$state;$s['jobs'][$id]['updated']=$now;
   }else{
     // Acknowledge stale reports so the device cannot get stuck retrying one forever.
     // Preserve the recorded result; never enqueue or retry a send here.
     $out['ignored']=true;$out['state']=$old;
   }
 }elseif($op==='status'){
   $out['heartbeat']=$s['heartbeat'];$out['jobs']=array_values($s['jobs']);
 }else reply(400,['error'=>'invalid operation']);
 $tmp=tempnam($dir,'gw-');if(!$tmp||file_put_contents($tmp,json_encode($s,JSON_THROW_ON_ERROR))===false||!rename($tmp,$file))reply(503,['error'=>'save failed']);chmod($file,0600);
 flock($lock,LOCK_UN);fclose($lock);reply(200,$out);
}catch(Throwable $e){reply(500,['error'=>'gateway processing failed']);}
